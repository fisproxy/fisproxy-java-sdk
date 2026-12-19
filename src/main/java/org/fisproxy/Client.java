package org.fisproxy;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Predicate;
import org.fisproxy.internal.Hmac;
import org.fisproxy.internal.Json;

/**
 * User-token client for start / status / change-ip / stop, with both blocking and
 * non-blocking {@link CompletableFuture} APIs.
 *
 * <p>Create the token on the signed-in API page. Pass it as Bearer; this client
 * does not implement a browser login flow.
 *
 * <p>Every endpoint has a synchronous method (for example {@link #start(StartOptions)}) and an
 * asynchronous counterpart returning a cancellable {@link CompletableFuture} (for example
 * {@link #startAsync(StartOptions)}). Cancelling a returned future aborts the in-flight HTTP
 * request or polling timer.
 */
public class Client implements AutoCloseable {
    public static final String DEFAULT_BASE_URL = "https://api.fisproxy.org";
    static final Duration DEFAULT_TIMEOUT = Duration.ofSeconds(30);
    private static final int ADMISSION_REFRESH_SKEW_SECONDS = 5;
    private static final long MIN_POLL_INTERVAL_NANOS = 50_000_000L;
    private static final Set<String> REFRESHABLE_ADMISSION_CODES = Set.of(
            "ADMISSION_EXPIRED",
            "ADMISSION_PROCESS_EXPIRED",
            "ADMISSION_INVALID",
            "EDGE_ADMISSION_EXPIRED",
            "REQUEST_TIMESTAMP_INVALID");
    private static final Set<String> IDENTITY_TERMINATION_CODES = Set.of(
            "USER_BANNED",
            "ACCOUNT_PERMANENTLY_BANNED",
            "SESSION_EXPIRED",
            "SESSION_REVOKED",
            "TOKEN_REVOKED");
    private static final Set<String> UNSIGNED_PATHS = Set.of("/api/v1/auth/admission");

    private final String token;
    private final String baseUrl;
    private final String clientId;
    private final Duration timeout;
    private final String userAgent;
    private final Transport transport;
    private final HttpClient httpClient;
    private final Object lock = new Object();
    private Admission admission;
    private CompletableFuture<Admission> admissionInFlight;
    private ScheduledExecutorService scheduler;

    public Client(String token) {
        this(token, ClientOptions.defaults());
    }

    public Client(String token, ClientOptions options) {
        if (options == null) {
            options = ClientOptions.defaults();
        }
        String cleaned = token == null ? "" : token.strip();
        if (cleaned.isEmpty()) {
            throw new IllegalArgumentException("token is required");
        }
        String generated = (options.clientId() == null || options.clientId().isBlank())
                ? UUID.randomUUID().toString().replace("-", "")
                : options.clientId();
        if (!Hmac.validClientId(generated)) {
            throw new IllegalArgumentException("client_id must match [A-Za-z0-9._~:-]{1,96}");
        }
        String base = options.baseUrl() == null || options.baseUrl().isBlank()
                ? DEFAULT_BASE_URL
                : options.baseUrl();
        this.token = cleaned;
        this.baseUrl = stripTrailingSlash(base);
        this.clientId = generated;
        this.timeout = options.timeout() == null ? DEFAULT_TIMEOUT : options.timeout();
        this.userAgent = options.userAgent() == null || options.userAgent().isBlank()
                ? "fisproxy-java/" + Version.VERSION
                : options.userAgent();
        this.transport = options.transport();
        if (this.transport != null) {
            this.httpClient = null;
        } else if (options.httpClient() != null) {
            this.httpClient = options.httpClient();
        } else {
            this.httpClient = HttpClient.newBuilder()
                    .connectTimeout(this.timeout)
                    .followRedirects(HttpClient.Redirect.NEVER)
                    .build();
        }
    }

    public static Client fromEnv() {
        return fromEnv(System.getenv(), ClientOptions.defaults());
    }

    public static Client fromEnv(ClientOptions options) {
        return fromEnv(System.getenv(), options);
    }

    static Client fromEnv(Map<String, String> env, ClientOptions options) {
        if (options == null) {
            options = ClientOptions.defaults();
        }
        String token = trimToNull(env == null ? null : env.get("FISPROXY_API_TOKEN"));
        if (token == null) {
            throw new IllegalArgumentException("FISPROXY_API_TOKEN is required");
        }
        String base = firstNonBlank(options.baseUrl(), env == null ? null : env.get("FISPROXY_API_BASE"), DEFAULT_BASE_URL);
        String clientId = firstNonBlank(options.clientId(), env == null ? null : env.get("FISPROXY_CLIENT_ID"), null);
        return new Client(token, ClientOptions.builder()
                .baseUrl(base)
                .clientId(clientId)
                .timeout(options.timeout())
                .userAgent(options.userAgent())
                .httpClient(options.httpClient())
                .transport(options.transport())
                .build());
    }

    public String baseUrl() {
        return baseUrl;
    }

    public String clientId() {
        return clientId;
    }

    @Override
    public void close() {
        ScheduledExecutorService toShutdown;
        synchronized (lock) {
            admission = null;
            admissionInFlight = null;
            toShutdown = scheduler;
            scheduler = null;
        }
        if (toShutdown != null) {
            toShutdown.shutdownNow();
        }
    }

    // -------------------------------------------------------------------------
    // User profile, services, entrances, and previous NFA
    // -------------------------------------------------------------------------

    /** Fetches current account profile, balances, and active session ({@code GET /api/v1/me}). */
    public UserProfile me() {
        return await(meAsync());
    }

    /** Async variant of {@link #me()}. */
    public CompletableFuture<UserProfile> meAsync() {
        return mapAsync(requestAsync("GET", "/api/v1/me"), UserProfile::fromResponse);
    }

    /** Lists services visible to the current user ({@code GET /api/v1/me/services}). */
    public List<ServiceInfo> services() {
        return await(servicesAsync());
    }

    /** Async variant of {@link #services()}. */
    public CompletableFuture<List<ServiceInfo>> servicesAsync() {
        return mapAsync(requestAsync("GET", "/api/v1/me/services"), payload -> {
            Object items = payload.get("services");
            if (!(items instanceof List<?> list)) {
                return List.of();
            }
            List<ServiceInfo> result = new ArrayList<>();
            for (Object item : list) {
                if (item instanceof Map<?, ?>) {
                    result.add(ServiceInfo.fromMapping(item));
                }
            }
            return List.copyOf(result);
        });
    }

    /** Fetches current session status and connection entrances ({@code GET /api/v1/sessions/status}). */
    public SessionStatus status() {
        return await(statusAsync());
    }

    /** Async variant of {@link #status()}. */
    public CompletableFuture<SessionStatus> statusAsync() {
        return mapAsync(requestAsync("GET", "/api/v1/sessions/status"), SessionStatus::fromResponse);
    }

    /** Lists connection entrances for the default service ({@code GET /api/v1/me/entrances}). */
    public List<Entrance> entrances() {
        return entrances(null);
    }

    /** Async variant of {@link #entrances()}. */
    public CompletableFuture<List<Entrance>> entrancesAsync() {
        return entrancesAsync(null);
    }

    /** Lists connection entrances for {@code serviceId} ({@code GET /api/v1/me/entrances?serviceId=}). */
    public List<Entrance> entrances(String serviceId) {
        return await(entrancesAsync(serviceId));
    }

    /** Async variant of {@link #entrances(String)}. */
    public CompletableFuture<List<Entrance>> entrancesAsync(String serviceId) {
        Map<String, Object> query = new LinkedHashMap<>();
        if (serviceId != null) {
            query.put("serviceId", serviceId);
        }
        CompletableFuture<Map<String, Object>> req = requestAsync(
                "GET", "/api/v1/me/entrances", RequestOptions.builder().query(query).build());
        return mapAsync(req, payload -> {
            Object items = payload.get("entrances");
            if (!(items instanceof List<?> list)) {
                return List.of();
            }
            List<Entrance> result = new ArrayList<>();
            for (Object item : list) {
                result.add(Entrance.fromMapping(item));
            }
            return List.copyOf(result);
        });
    }

    /** Lists reusable previous NFA accounts for Hypixel ({@code GET /api/v1/me/previous-nfa}). */
    public PreviousNfaPage previousNfa() {
        return previousNfa(PreviousNfaOptions.defaults());
    }

    /** Async variant of {@link #previousNfa()}. */
    public CompletableFuture<PreviousNfaPage> previousNfaAsync() {
        return previousNfaAsync(PreviousNfaOptions.defaults());
    }

    /**
     * Lists reusable previous NFA accounts for a target server ({@code GET /api/v1/me/previous-nfa}).
     * Pass a reusable item's {@link PreviousNfaPage.PreviousNfaItem#selectionId()} into
     * {@link StartOptions.Builder#reuseNfaItemId(String)}.
     */
    public PreviousNfaPage previousNfa(PreviousNfaOptions options) {
        return await(previousNfaAsync(options));
    }

    /** Async variant of {@link #previousNfa(PreviousNfaOptions)}. */
    public CompletableFuture<PreviousNfaPage> previousNfaAsync(PreviousNfaOptions options) {
        if (options == null) {
            options = PreviousNfaOptions.defaults();
        }
        Map<String, Object> query = new LinkedHashMap<>();
        if (options.target() != null) {
            query.put("target", options.target());
        }
        if (options.cursor() != null) {
            query.put("cursor", options.cursor());
        }
        if (options.limit() != null) {
            query.put("limit", String.valueOf(options.limit()));
        }
        CompletableFuture<Map<String, Object>> req = requestAsync(
                "GET", "/api/v1/me/previous-nfa", RequestOptions.builder().query(query).build());
        return mapAsync(req, PreviousNfaPage::fromResponse);
    }

    // -------------------------------------------------------------------------
    // Session lifecycle: start, changeIp, stop
    // -------------------------------------------------------------------------

    /** Queues a session start with default options and waits until it finishes. */
    public Operation start() {
        return start(StartOptions.defaults());
    }

    /** Async variant of {@link #start()}. */
    public CompletableFuture<Operation> startAsync() {
        return startAsync(StartOptions.defaults());
    }

    /**
     * Queues a session start ({@code POST /api/v1/sessions/start}, HTTP 202).
     * When {@link StartOptions#shouldWait()} is {@code true} (default), polls until terminal status.
     */
    public Operation start(StartOptions options) {
        return await(startAsync(options));
    }

    /** Async variant of {@link #start(StartOptions)}. Cancelling the future aborts HTTP or polling. */
    public CompletableFuture<Operation> startAsync(StartOptions options) {
        StartOptions opts = options == null ? StartOptions.defaults() : options;
        Map<String, Object> body = new LinkedHashMap<>();
        if (opts.serviceId() != null) {
            body.put("serviceId", opts.serviceId());
        }
        if (opts.target() != null) {
            body.put("target", opts.target());
        }
        if (opts.autoNfa() != null) {
            body.put("autoNfa", opts.autoNfa());
        }
        if (opts.nfaItemId() != null) {
            body.put("nfaItemId", opts.nfaItemId());
        }
        if (opts.reuseNfaItemId() != null) {
            body.put("reuseNfaItemId", opts.reuseNfaItemId());
        }
        if (opts.nfaSource() != null) {
            body.put("nfaSource", opts.nfaSource());
        }
        if (opts.nfaSku() != null) {
            body.put("nfaSku", opts.nfaSku());
        }
        if (opts.tryPreviousNfa() != null) {
            body.put("tryPreviousNfa", opts.tryPreviousNfa());
        }
        if (opts.personalMinecraftUuid() != null) {
            body.put("personalMinecraftUuid", opts.personalMinecraftUuid());
        }
        String idempotency = opts.idempotencyKey() == null || opts.idempotencyKey().isBlank()
                ? newIdempotencyKey()
                : opts.idempotencyKey();
        CompletableFuture<Operation> enqueue = mapAsync(
                requestAsync("POST", "/api/v1/sessions/start", RequestOptions.builder()
                        .jsonBody(body)
                        .idempotencyKey(idempotency)
                        .build()),
                Client::operationFromPayload);
        if (!opts.shouldWait()) {
            return enqueue;
        }
        return composeCancellable(enqueue, operation -> waitOperationAsync(operation.id(), WaitOptions.builder()
                .timeoutSeconds(opts.timeoutSeconds())
                .intervalSeconds(opts.intervalSeconds())
                .build()));
    }

    /** Requests an exit IP rotation with default options and waits for route ACK. */
    public Operation changeIp() {
        return changeIp(ChangeIpOptions.defaults());
    }

    /** Async variant of {@link #changeIp()}. */
    public CompletableFuture<Operation> changeIpAsync() {
        return changeIpAsync(ChangeIpOptions.defaults());
    }

    /**
     * Requests an exit IP rotation ({@code POST /api/v1/sessions/change-ip}, HTTP 202).
     * When {@link ChangeIpOptions#shouldWait()} and {@link ChangeIpOptions#waitRouteAck()} are both
     * {@code true} (default), polls within a single {@code timeoutSeconds} budget until the operation
     * reaches a terminal state and {@link Operation#routeAcked()} is {@code true}.
     */
    public Operation changeIp(ChangeIpOptions options) {
        return await(changeIpAsync(options));
    }

    /** Async variant of {@link #changeIp(ChangeIpOptions)}. Cancelling the future aborts HTTP or polling. */
    public CompletableFuture<Operation> changeIpAsync(ChangeIpOptions options) {
        ChangeIpOptions opts = options == null ? ChangeIpOptions.defaults() : options;
        Map<String, Object> body = new LinkedHashMap<>();
        if (opts.preserveNfa() != null) {
            body.put("preserveNfa", opts.preserveNfa());
        }
        String idempotency = opts.idempotencyKey() == null || opts.idempotencyKey().isBlank()
                ? newIdempotencyKey()
                : opts.idempotencyKey();
        CompletableFuture<Operation> enqueue = mapAsync(
                requestAsync("POST", "/api/v1/sessions/change-ip", RequestOptions.builder()
                        .jsonBody(body)
                        .idempotencyKey(idempotency)
                        .build()),
                Client::operationFromPayload);
        if (!opts.shouldWait()) {
            return enqueue;
        }
        Predicate<Operation> until = opts.waitRouteAck()
                ? item -> item.terminal() && (item.routeAcked() || !item.succeeded())
                : Operation::terminal;
        return composeCancellable(enqueue, operation -> waitOperationAsync(operation.id(), WaitOptions.builder()
                .timeoutSeconds(opts.timeoutSeconds())
                .intervalSeconds(opts.intervalSeconds())
                .until(until)
                .build()));
    }

    /** Stops the active session and returns billing settlement ({@code POST /api/v1/sessions/stop}). */
    public StopResult stop() {
        return await(stopAsync());
    }

    /** Async variant of {@link #stop()}. */
    public CompletableFuture<StopResult> stopAsync() {
        return mapAsync(
                requestAsync("POST", "/api/v1/sessions/stop", RequestOptions.builder()
                        .jsonBody(Map.of())
                        .build()),
                StopResult::fromResponse);
    }

    // -------------------------------------------------------------------------
    // Operations
    // -------------------------------------------------------------------------

    /** Fetches a single operation by ID ({@code GET /api/v1/operations/{id}}). */
    public Operation getOperation(String operationId) {
        return await(getOperationAsync(operationId));
    }

    /** Async variant of {@link #getOperation(String)}. */
    public CompletableFuture<Operation> getOperationAsync(String operationId) {
        String id = requireNonBlank(operationId, "operationId");
        return mapAsync(
                requestAsync("GET", "/api/v1/operations/" + Hmac.quote(id, "")),
                Client::operationFromPayload);
    }

    /** Lists operations for the current user ({@code GET /api/v1/operations}). */
    public List<Operation> listOperations() {
        return listOperations(ListOperationsOptions.defaults());
    }

    /** Async variant of {@link #listOperations()}. */
    public CompletableFuture<List<Operation>> listOperationsAsync() {
        return listOperationsAsync(ListOperationsOptions.defaults());
    }

    /** Lists operations with filters ({@code GET /api/v1/operations}). */
    public List<Operation> listOperations(ListOperationsOptions options) {
        return await(listOperationsAsync(options));
    }

    /** Async variant of {@link #listOperations(ListOperationsOptions)}. */
    public CompletableFuture<List<Operation>> listOperationsAsync(ListOperationsOptions options) {
        ListOperationsOptions opts = options == null ? ListOperationsOptions.defaults() : options;
        Map<String, Object> query = new LinkedHashMap<>();
        query.put("status", opts.status());
        query.put("displayStatus", opts.displayStatus());
        query.put("kind", opts.kind());
        query.put("resourceKey", opts.resourceKey());
        query.put("limit", opts.limit() == null ? null : String.valueOf(opts.limit()));
        CompletableFuture<Map<String, Object>> req = requestAsync(
                "GET", "/api/v1/operations", RequestOptions.builder().query(query).build());
        return mapAsync(req, payload -> {
            Object items = payload.get("operations");
            if (!(items instanceof List<?> list)) {
                return List.of();
            }
            List<Operation> result = new ArrayList<>();
            for (Object item : list) {
                result.add(Operation.fromMapping(item));
            }
            return List.copyOf(result);
        });
    }

    /** Requests cancellation of an operation ({@code POST /api/v1/operations/{id}/cancel}). */
    public Operation cancelOperation(String operationId) {
        return await(cancelOperationAsync(operationId));
    }

    /** Async variant of {@link #cancelOperation(String)}. */
    public CompletableFuture<Operation> cancelOperationAsync(String operationId) {
        String id = requireNonBlank(operationId, "operationId");
        return mapAsync(
                requestAsync(
                        "POST",
                        "/api/v1/operations/" + Hmac.quote(id, "") + "/cancel",
                        RequestOptions.builder().jsonBody(Map.of()).build()),
                Client::operationFromPayload);
    }

    /** Polls an operation until it reaches a terminal status. */
    public Operation waitOperation(String operationId) {
        return waitOperation(operationId, WaitOptions.defaults());
    }

    /** Async variant of {@link #waitOperation(String)}. */
    public CompletableFuture<Operation> waitOperationAsync(String operationId) {
        return waitOperationAsync(operationId, WaitOptions.defaults());
    }

    /** Polls an operation until {@link WaitOptions#until()} matches or the timeout expires. */
    public Operation waitOperation(String operationId, WaitOptions options) {
        return await(waitOperationAsync(operationId, options));
    }

    /**
     * Non-blocking poll of an operation. Uses a daemon scheduler instead of {@link Thread#sleep(long)}.
     * Cancelling the returned {@link CompletableFuture} immediately cancels any in-flight poll or pending timer.
     */
    public CompletableFuture<Operation> waitOperationAsync(String operationId, WaitOptions options) {
        String id = requireNonBlank(operationId, "operationId");
        WaitOptions opts = options == null ? WaitOptions.defaults() : options;
        long timeoutNanos = validateNonNegativeSecondsToNanos(opts.timeoutSeconds(), "timeoutSeconds");
        long intervalNanos = Math.max(
                MIN_POLL_INTERVAL_NANOS,
                validateNonNegativeSecondsToNanos(opts.intervalSeconds(), "intervalSeconds"));
        Predicate<Operation> predicate = opts.until() == null ? Operation::terminal : opts.until();
        long deadlineNanos = System.nanoTime() + timeoutNanos;

        CompletableFuture<Operation> result = new CompletableFuture<>();
        if (timeoutNanos <= 0L) {
            result.completeExceptionally(new OperationTimeoutException(id, null));
            return result;
        }

        AtomicReference<CompletableFuture<Operation>> inFlight = new AtomicReference<>();
        AtomicReference<ScheduledFuture<?>> scheduled = new AtomicReference<>();
        result.whenComplete((value, error) -> {
            if (result.isCancelled()) {
                CompletableFuture<Operation> current = inFlight.getAndSet(null);
                if (current != null) {
                    current.cancel(true);
                }
                ScheduledFuture<?> timer = scheduled.getAndSet(null);
                if (timer != null) {
                    timer.cancel(true);
                }
            }
        });

        Runnable poll = new Runnable() {
            @Override
            public void run() {
                if (result.isDone()) {
                    return;
                }
                CompletableFuture<Operation> call = getOperationAsync(id);
                inFlight.set(call);
                if (result.isCancelled()) {
                    call.cancel(true);
                    return;
                }
                call.whenComplete((op, error) -> {
                    inFlight.compareAndSet(call, null);
                    if (result.isDone()) {
                        return;
                    }
                    if (error != null) {
                        result.completeExceptionally(unwrap(error));
                        return;
                    }
                    try {
                        if (predicate.test(op)) {
                            if (op.failed() || op.canceled()) {
                                result.completeExceptionally(new OperationFailedException(op));
                            } else {
                                result.complete(op);
                            }
                            return;
                        }
                    } catch (Throwable predicateError) {
                        result.completeExceptionally(predicateError);
                        return;
                    }
                    long remainingNanos = deadlineNanos - System.nanoTime();
                    if (remainingNanos <= 0L) {
                        result.completeExceptionally(new OperationTimeoutException(id, op));
                        return;
                    }
                    long delayNanos = Math.min(remainingNanos, intervalNanos);
                    try {
                        ScheduledFuture<?> timer = getScheduler().schedule(this, delayNanos, TimeUnit.NANOSECONDS);
                        scheduled.set(timer);
                        if (result.isCancelled()) {
                            timer.cancel(true);
                        }
                    } catch (Throwable scheduleError) {
                        result.completeExceptionally(new TransportException(
                                0,
                                Map.of("errorCode", "TRANSPORT_ERROR", "message", "scheduler unavailable"),
                                scheduleError));
                    }
                });
            }
        };

        poll.run();
        return result;
    }

    // -------------------------------------------------------------------------
    // Low-level signed request
    // -------------------------------------------------------------------------

    /** Sends an authenticated, HMAC-signed JSON request. */
    public Map<String, Object> request(String method, String path) {
        return request(method, path, RequestOptions.none());
    }

    /** Async variant of {@link #request(String, String)}. */
    public CompletableFuture<Map<String, Object>> requestAsync(String method, String path) {
        return requestAsync(method, path, RequestOptions.none());
    }

    /** Sends an authenticated, HMAC-signed JSON request with optional query, body, and idempotency key. */
    public Map<String, Object> request(String method, String path, RequestOptions options) {
        return await(requestAsync(method, path, options));
    }

    /** Async variant of {@link #request(String, String, RequestOptions)}. */
    public CompletableFuture<Map<String, Object>> requestAsync(String method, String path, RequestOptions options) {
        if (options == null) {
            options = RequestOptions.none();
        }
        if (method == null || method.isBlank()) {
            throw new IllegalArgumentException("method is required");
        }
        if (path == null || !path.startsWith("/") || path.startsWith("//") || path.contains("\\")) {
            throw new IllegalArgumentException("path must be an absolute URL path");
        }
        String target = Hmac.withQuery(path, options.query());
        String methodUpper = method.toUpperCase(Locale.ROOT);
        byte[] body;
        String contentType;
        if (options.jsonBody() == null) {
            body = new byte[0];
            contentType = "";
        } else {
            body = Json.dumps(new LinkedHashMap<>(options.jsonBody()));
            contentType = "application/json";
        }
        String pathname = path.split("\\?", 2)[0];
        boolean shouldSign = options.sign() == null ? !UNSIGNED_PATHS.contains(pathname) : options.sign();
        String idempotency = options.idempotencyKey() == null ? "" : options.idempotencyKey();
        return sendAsync(methodUpper, target, body, contentType, idempotency, shouldSign, true);
    }

    // -------------------------------------------------------------------------
    // Internal async pipeline & admission management
    // -------------------------------------------------------------------------

    private CompletableFuture<Map<String, Object>> sendAsync(
            String method,
            String target,
            byte[] body,
            String contentType,
            String idempotencyKey,
            boolean sign,
            boolean allowRefresh) {
        Map<String, String> baseHeaders = new LinkedHashMap<>();
        baseHeaders.put("Accept", "application/json");
        baseHeaders.put("Authorization", "Bearer " + token);
        baseHeaders.put("User-Agent", userAgent);
        baseHeaders.put("X-FP-Content-Length", Integer.toString(body.length));
        baseHeaders.put("X-FP-Content-SHA256", Hmac.sha256B64Url(body));
        if (!contentType.isEmpty()) {
            baseHeaders.put("Content-Type", contentType);
        }
        if (!idempotencyKey.isEmpty()) {
            baseHeaders.put("Idempotency-Key", idempotencyKey);
        }

        if (!sign) {
            return dispatchAsync(method, target, baseHeaders, body, null, contentType, idempotencyKey, false, false);
        }

        CompletableFuture<Admission> admissionFuture = ensureAdmissionAsync();
        return composeCancellable(admissionFuture, current -> {
            Map<String, String> headers = new LinkedHashMap<>(baseHeaders);
            headers.putAll(signatureHeaders(current, method, target, body, contentType, idempotencyKey));
            return dispatchAsync(method, target, headers, body, current, contentType, idempotencyKey, true, allowRefresh);
        });
    }

    private CompletableFuture<Map<String, Object>> dispatchAsync(
            String method,
            String target,
            Map<String, String> headers,
            byte[] body,
            Admission usedAdmission,
            String contentType,
            String idempotencyKey,
            boolean sign,
            boolean allowRefresh) {
        CompletableFuture<RawResponse> rawFuture = doTransportAsync(
                method, baseUrl + target, headers, body.length == 0 ? null : body);
        return composeCancellable(rawFuture, response -> {
            Object payload = decodePayload(response);
            if (sign && allowRefresh && isRefreshableAdmissionFailure(response.status(), payload)) {
                invalidateAdmission(usedAdmission);
                return sendAsync(method, target, body, contentType, idempotencyKey, true, false);
            }
            if (response.status() >= 400 || isErrorPayload(payload)) {
                return CompletableFuture.failedFuture(errorFromResponse(response.status(), payload));
            }
            if (!(payload instanceof Map<?, ?>)) {
                return CompletableFuture.failedFuture(new FisProxyException(response.status(), Map.of(
                        "errorCode", "INVALID_RESPONSE",
                        "message", "expected a JSON object")));
            }
            return CompletableFuture.completedFuture(Json.asObject(payload));
        });
    }

    /**
     * Returns a valid admission, coalescing concurrent refresh requests without holding {@code lock}
     * across network I/O. Returns a defensive {@link CompletableFuture#copy()} for shared exchanges
     * so cancelling one caller does not abort admission for sibling callers.
     */
    private CompletableFuture<Admission> ensureAdmissionAsync() {
        long now = System.currentTimeMillis() / 1000L;
        CompletableFuture<Admission> pendingToStart = null;
        CompletableFuture<Admission> shared;
        synchronized (lock) {
            Admission current = admission;
            if (current != null && current.expiresAt > now + ADMISSION_REFRESH_SKEW_SECONDS) {
                return CompletableFuture.completedFuture(current);
            }
            if (admissionInFlight == null) {
                pendingToStart = new CompletableFuture<>();
                admissionInFlight = pendingToStart;
            }
            shared = admissionInFlight;
        }
        if (pendingToStart != null) {
            CompletableFuture<Admission> target = pendingToStart;
            exchangeAdmissionAsync().whenComplete((credential, error) -> {
                synchronized (lock) {
                    if (admissionInFlight == target) {
                        admissionInFlight = null;
                    }
                    if (error == null && credential != null) {
                        admission = credential;
                    }
                }
                if (error != null) {
                    target.completeExceptionally(unwrap(error));
                } else {
                    target.complete(credential);
                }
            });
        }
        return shared.copy();
    }

    private void invalidateAdmission(Admission expected) {
        synchronized (lock) {
            if (admission == expected) {
                admission = null;
            }
        }
    }

    private CompletableFuture<Admission> exchangeAdmissionAsync() {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("clientId", clientId);
        return mapAsync(
                sendAsync(
                        "POST",
                        "/api/v1/auth/admission",
                        Json.dumps(body),
                        "application/json",
                        "",
                        false,
                        false),
                this::parseAdmissionResponse);
    }

    private Admission parseAdmissionResponse(Map<String, Object> payload) {
        Object admissionToken = payload.get("admission");
        Object requestKey = payload.get("requestKey");
        Object subject = payload.get("subject");
        Object admissionId = payload.get("admissionId");
        Long expiresAt = Hmac.asLong(payload.get("expiresAt"));
        Long serverTime = Hmac.asLong(payload.get("serverTime"));
        Object serverEpoch = payload.get("serverEpoch");
        if (!Boolean.TRUE.equals(payload.get("ok"))
                || !(admissionToken instanceof String admissionText)
                || !(requestKey instanceof String requestKeyText)
                || !(subject instanceof String subjectText)
                || !(admissionId instanceof String admissionIdText)
                || expiresAt == null
                || serverTime == null
                || !(serverEpoch instanceof String)) {
            throw new AdmissionException(500, Map.of(
                    "errorCode", "INVALID_ADMISSION",
                    "message", "invalid admission exchange response"));
        }
        Map<String, Object> parsed;
        try {
            parsed = Hmac.parseAdmissionPayload(admissionText);
        } catch (IllegalArgumentException exception) {
            throw new AdmissionException(500, Map.of(
                    "errorCode", "INVALID_ADMISSION",
                    "message", "invalid admission exchange response"));
        }
        if (!subjectText.equals(parsed.get("subject"))
                || !admissionIdText.equals(parsed.get("admissionId"))
                || !clientId.equals(parsed.get("clientId"))
                || !expiresAt.equals(Hmac.asLong(parsed.get("expiresAt")))) {
            throw new AdmissionException(500, Map.of(
                    "errorCode", "INVALID_ADMISSION",
                    "message", "admission payload mismatch"));
        }
        return new Admission(
                admissionText,
                requestKeyText,
                subjectText,
                admissionIdText,
                expiresAt,
                parsed,
                serverTime - System.currentTimeMillis(),
                0L);
    }

    private Map<String, String> signatureHeaders(
            Admission current,
            String method,
            String target,
            byte[] body,
            String contentType,
            String idempotencyKey) {
        long seqValue = current.nextSequence();
        String sequence = Hmac.formatSequence(seqValue);
        String timestamp = Long.toString(System.currentTimeMillis() + current.clockOffsetMs);
        if (timestamp.length() != 13) {
            throw new AdmissionException(400, Map.of(
                    "errorCode", "REQUEST_TIMESTAMP_INVALID",
                    "message", "signed timestamp must be 13-digit unix milliseconds"));
        }
        String contentLength = Integer.toString(body.length);
        String bodySha256 = Hmac.sha256B64Url(body);
        String canonical = Hmac.canonicalRequest(
                String.valueOf(current.payload.get("aud")),
                String.valueOf(current.payload.get("subject")),
                String.valueOf(current.payload.get("credentialId")),
                String.valueOf(current.payload.get("admissionId")),
                String.valueOf(current.payload.get("clientId")),
                sequence,
                timestamp,
                method,
                target,
                contentType,
                contentLength,
                idempotencyKey,
                bodySha256);
        String signature = Hmac.signRequest(current.requestKey, canonical);
        Map<String, String> headers = new LinkedHashMap<>();
        headers.put("X-FP-Admission", current.admission);
        headers.put("X-FP-Subject", current.subject);
        headers.put("X-FP-Timestamp", timestamp);
        headers.put("X-FP-Client", String.valueOf(current.payload.get("clientId")));
        headers.put("X-FP-Sequence", sequence);
        headers.put("X-FP-Content-Length", contentLength);
        headers.put("X-FP-Content-SHA256", bodySha256);
        headers.put("X-FP-Signature", signature);
        return headers;
    }

    private CompletableFuture<RawResponse> doTransportAsync(
            String method, String url, Map<String, String> headers, byte[] body) {
        if (transport != null) {
            CompletableFuture<RawResponse> upstream;
            try {
                upstream = transport.exchangeAsync(method, url, headers, body);
            } catch (Throwable error) {
                return CompletableFuture.failedFuture(wrapTransportError(error));
            }
            return wrapTransportFuture(upstream);
        }

        HttpRequest request;
        try {
            HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create(url)).timeout(timeout);
            HttpRequest.BodyPublisher publisher = (body == null || body.length == 0)
                    ? HttpRequest.BodyPublishers.noBody()
                    : HttpRequest.BodyPublishers.ofByteArray(body);
            builder.method(method, publisher);
            for (Map.Entry<String, String> header : headers.entrySet()) {
                builder.header(header.getKey(), header.getValue());
            }
            request = builder.build();
        } catch (Throwable error) {
            return CompletableFuture.failedFuture(wrapTransportError(error));
        }

        CompletableFuture<HttpResponse<byte[]>> httpFuture =
                httpClient.sendAsync(request, HttpResponse.BodyHandlers.ofByteArray());
        CompletableFuture<RawResponse> result = new CompletableFuture<>();
        result.whenComplete((value, error) -> {
            if (result.isCancelled()) {
                httpFuture.cancel(true);
            }
        });
        httpFuture.whenComplete((response, error) -> {
            if (error != null) {
                Throwable cause = unwrap(error);
                if (cause instanceof CancellationException) {
                    result.cancel(true);
                } else {
                    result.completeExceptionally(wrapTransportError(cause));
                }
                return;
            }
            Map<String, String> responseHeaders = new LinkedHashMap<>();
            response.headers().map().forEach((name, values) -> {
                if (!values.isEmpty()) {
                    responseHeaders.put(name, values.get(0));
                }
            });
            result.complete(new RawResponse(response.statusCode(), responseHeaders, response.body()));
        });
        return result;
    }

    private static CompletableFuture<RawResponse> wrapTransportFuture(CompletableFuture<RawResponse> upstream) {
        CompletableFuture<RawResponse> result = new CompletableFuture<>();
        result.whenComplete((value, error) -> {
            if (result.isCancelled()) {
                upstream.cancel(true);
            }
        });
        upstream.whenComplete((response, error) -> {
            if (error != null) {
                Throwable cause = unwrap(error);
                if (cause instanceof CancellationException) {
                    result.cancel(true);
                } else {
                    result.completeExceptionally(wrapTransportError(cause));
                }
            } else {
                result.complete(response);
            }
        });
        return result;
    }

    private static Throwable wrapTransportError(Throwable error) {
        if (error instanceof FisProxyException || error instanceof Error) {
            return error;
        }
        String message = error.getMessage() == null || error.getMessage().isBlank()
                ? error.toString()
                : error.getMessage();
        return new TransportException(
                0,
                Map.of("errorCode", "TRANSPORT_ERROR", "message", message),
                error);
    }

    private ScheduledExecutorService getScheduler() {
        synchronized (lock) {
            if (scheduler == null || scheduler.isShutdown()) {
                scheduler = Executors.newSingleThreadScheduledExecutor(runnable -> {
                    Thread thread = new Thread(runnable, "fisproxy-scheduler");
                    thread.setDaemon(true);
                    return thread;
                });
            }
            return scheduler;
        }
    }

    private static <T> T await(CompletableFuture<T> future) {
        try {
            return future.get();
        } catch (InterruptedException exception) {
            future.cancel(true);
            Thread.currentThread().interrupt();
            throw new TransportException(
                    0,
                    Map.of("errorCode", "TRANSPORT_ERROR", "message", "interrupted"),
                    exception);
        } catch (CancellationException exception) {
            throw new TransportException(
                    0,
                    Map.of("errorCode", "TRANSPORT_ERROR", "message", "canceled"),
                    exception);
        } catch (ExecutionException exception) {
            Throwable cause = unwrap(exception);
            if (cause instanceof RuntimeException runtime) {
                throw runtime;
            }
            if (cause instanceof Error error) {
                throw error;
            }
            throw new TransportException(
                    0,
                    Map.of("errorCode", "TRANSPORT_ERROR", "message", cause.toString()),
                    cause);
        }
    }

    private static <T, R> CompletableFuture<R> mapAsync(
            CompletableFuture<T> source, java.util.function.Function<T, R> mapper) {
        CompletableFuture<R> result = new CompletableFuture<>();
        result.whenComplete((value, error) -> {
            if (result.isCancelled()) {
                source.cancel(true);
            }
        });
        source.whenComplete((value, error) -> {
            if (error != null) {
                Throwable cause = unwrap(error);
                if (cause instanceof CancellationException) {
                    result.cancel(true);
                } else {
                    result.completeExceptionally(cause);
                }
                return;
            }
            try {
                result.complete(mapper.apply(value));
            } catch (Throwable mappingError) {
                result.completeExceptionally(mappingError);
            }
        });
        return result;
    }

    private static <T, R> CompletableFuture<R> composeCancellable(
            CompletableFuture<T> first,
            java.util.function.Function<T, CompletableFuture<R>> nextFactory) {
        CompletableFuture<R> result = new CompletableFuture<>();
        AtomicReference<CompletableFuture<R>> secondRef = new AtomicReference<>();
        result.whenComplete((value, error) -> {
            if (result.isCancelled()) {
                first.cancel(true);
                CompletableFuture<R> second = secondRef.getAndSet(null);
                if (second != null) {
                    second.cancel(true);
                }
            }
        });
        first.whenComplete((value, error) -> {
            if (result.isDone()) {
                return;
            }
            if (error != null) {
                Throwable cause = unwrap(error);
                if (cause instanceof CancellationException) {
                    result.cancel(true);
                } else {
                    result.completeExceptionally(cause);
                }
                return;
            }
            CompletableFuture<R> second;
            try {
                second = nextFactory.apply(value);
            } catch (Throwable factoryError) {
                result.completeExceptionally(factoryError);
                return;
            }
            secondRef.set(second);
            if (result.isCancelled()) {
                second.cancel(true);
                return;
            }
            second.whenComplete((finalValue, finalError) -> {
                secondRef.compareAndSet(second, null);
                if (finalError != null) {
                    Throwable cause = unwrap(finalError);
                    if (cause instanceof CancellationException) {
                        result.cancel(true);
                    } else {
                        result.completeExceptionally(cause);
                    }
                } else {
                    result.complete(finalValue);
                }
            });
        });
        return result;
    }

    private static Throwable unwrap(Throwable error) {
        Throwable current = error;
        while ((current instanceof CompletionException || current instanceof ExecutionException)
                && current.getCause() != null) {
            current = current.getCause();
        }
        return current;
    }

    private static Object decodePayload(RawResponse response) {
        byte[] body = response.bodyRaw();
        if (body.length == 0) {
            return Map.of();
        }
        String text = new String(body, StandardCharsets.UTF_8);
        try {
            return Json.parse(text);
        } catch (RuntimeException exception) {
            String snippet = text.length() > 300 ? text.substring(0, 300) : text;
            return Map.of(
                    "errorCode", "INVALID_RESPONSE",
                    "message", snippet.isEmpty() ? "HTTP " + response.status() : snippet);
        }
    }

    private static boolean isErrorPayload(Object payload) {
        if (!(payload instanceof Map<?, ?> map)) {
            return false;
        }
        if (Boolean.TRUE.equals(map.get("ok"))) {
            return false;
        }
        return Boolean.FALSE.equals(map.get("ok")) || Boolean.FALSE.equals(map.get("success"));
    }

    private static boolean isRefreshableAdmissionFailure(int status, Object payload) {
        if (status != 401 && status != 403) {
            return false;
        }
        return REFRESHABLE_ADMISSION_CODES.contains(FisProxyException.errorCodeOf(payload));
    }

    private static Operation operationFromPayload(Map<String, Object> payload) {
        Object operation = payload.get("operation");
        return Operation.fromMapping(operation != null ? operation : payload);
    }

    private static FisProxyException errorFromResponse(int status, Object payload) {
        Map<String, Object> data = payload instanceof Map<?, ?> map
                ? Json.asObject(map)
                : Map.of("message", String.valueOf(payload));
        String code = FisProxyException.errorCodeOf(data);
        if (IDENTITY_TERMINATION_CODES.contains(code) || (status == 401 && (code.isEmpty() || "UNAUTHORIZED".equals(code)))) {
            return new AuthException(status, data);
        }
        if (REFRESHABLE_ADMISSION_CODES.contains(code) || code.startsWith("ADMISSION_") || code.startsWith("REQUEST_")) {
            return new AdmissionException(status, data);
        }
        if (status == 409 || "OPERATION_CONFLICT".equals(code)) {
            return new ConflictException(status, data);
        }
        return new FisProxyException(status, data, FisProxyException.errorMessageOf(data, "HTTP " + status));
    }

    private static String newIdempotencyKey() {
        return UUID.randomUUID().toString();
    }

    private static String requireNonBlank(String value, String field) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(field + " is required");
        }
        return value;
    }

    private static long validateNonNegativeSecondsToNanos(double seconds, String field) {
        if (Double.isNaN(seconds) || Double.isInfinite(seconds) || seconds < 0.0) {
            throw new IllegalArgumentException(field + " must be a finite non-negative number");
        }
        return (long) (seconds * 1_000_000_000.0);
    }

    private static String stripTrailingSlash(String value) {
        int end = value.length();
        while (end > 0 && value.charAt(end - 1) == '/') {
            end--;
        }
        return value.substring(0, end);
    }

    private static String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String stripped = value.strip();
        return stripped.isEmpty() ? null : stripped;
    }

    private static String firstNonBlank(String first, String second, String fallback) {
        String a = trimToNull(first);
        if (a != null) {
            return a;
        }
        String b = trimToNull(second);
        if (b != null) {
            return b;
        }
        return fallback;
    }

    private static final class Admission {
        private final String admission;
        private final String requestKey;
        private final String subject;
        private final String admissionId;
        private final long expiresAt;
        private final Map<String, Object> payload;
        private final long clockOffsetMs;
        private long sequence;

        private Admission(
                String admission,
                String requestKey,
                String subject,
                String admissionId,
                long expiresAt,
                Map<String, Object> payload,
                long clockOffsetMs,
                long sequence) {
            this.admission = admission;
            this.requestKey = requestKey;
            this.subject = subject;
            this.admissionId = admissionId;
            this.expiresAt = expiresAt;
            this.payload = payload;
            this.clockOffsetMs = clockOffsetMs;
            this.sequence = sequence;
        }

        private synchronized long nextSequence() {
            long current = sequence;
            sequence += 1;
            return current;
        }
    }
}
