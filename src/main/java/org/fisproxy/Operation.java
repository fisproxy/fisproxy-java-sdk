package org.fisproxy;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.fisproxy.internal.Json;

/** Async start / change-ip operation. */
public final class Operation {
    private static final Set<String> TERMINAL = Set.of("succeeded", "failed", "canceled");

    private final String id;
    private final String kind;
    private final String status;
    private final String displayStatus;
    private final String failureSeverity;
    private final String progressPhase;
    private final Map<String, Object> result;
    private final String message;
    private final String errorCode;
    private final String createdAt;
    private final String updatedAt;
    private final String completedAt;
    private final Map<String, Object> raw;

    public Operation(
            String id,
            String kind,
            String status,
            String progressPhase,
            Map<String, Object> result,
            String message,
            String errorCode,
            Map<String, Object> raw) {
        this(id, kind, status, null, null, progressPhase, result, message, errorCode, null, null, null, raw);
    }

    public Operation(
            String id,
            String kind,
            String status,
            String displayStatus,
            String failureSeverity,
            String progressPhase,
            Map<String, Object> result,
            String message,
            String errorCode,
            String createdAt,
            String updatedAt,
            String completedAt,
            Map<String, Object> raw) {
        this.id = id;
        this.kind = kind;
        this.status = status;
        this.displayStatus = displayStatus;
        this.failureSeverity = failureSeverity;
        this.progressPhase = progressPhase;
        this.result = Json.freeze(result);
        this.message = message;
        this.errorCode = errorCode;
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
        this.completedAt = completedAt;
        this.raw = Json.freeze(raw);
    }

    public static Operation fromMapping(Object value) {
        if (!(value instanceof Map<?, ?> map)) {
            throw new IllegalArgumentException("operation must be an object");
        }
        Map<String, Object> data = Json.asObject(map);
        Object resultValue = data.get("result");
        Map<String, Object> result = resultValue instanceof Map<?, ?> resultMap
                ? Json.asObject(resultMap)
                : Map.of();
        return new Operation(
                stringify(data.get("id")),
                stringify(data.get("kind")),
                stringify(data.get("status")),
                stringOrNull(data.get("displayStatus")),
                stringOrNull(data.get("failureSeverity")),
                stringify(data.get("progressPhase")),
                result,
                stringOrNull(data.get("message")),
                stringOrNull(data.get("errorCode")),
                stringOrNull(data.get("createdAt")),
                stringOrNull(data.get("updatedAt")),
                stringOrNull(data.get("completedAt")),
                data);
    }

    public String id() {
        return id;
    }

    public String kind() {
        return kind;
    }

    /** Parsed {@link OperationKind}, or {@code null} if unknown. */
    public OperationKind kindEnum() {
        return OperationKind.fromValue(kind);
    }

    public String status() {
        return status;
    }

    /** Parsed {@link OperationStatus}, or {@code null} if unknown. */
    public OperationStatus statusEnum() {
        return OperationStatus.fromValue(status);
    }

    /** User-facing display status (user-caused failures may appear as {@code canceled}), or {@code null}. */
    public String displayStatus() {
        return displayStatus;
    }

    /** Parsed {@link #displayStatus()}, or {@code null} if absent/unknown. */
    public OperationStatus displayStatusEnum() {
        return OperationStatus.fromValue(displayStatus);
    }

    /** Failure severity ({@code user} or {@code system}), or {@code null}. */
    public String failureSeverity() {
        return failureSeverity;
    }

    public String progressPhase() {
        return progressPhase;
    }

    public Map<String, Object> result() {
        return result;
    }

    public String message() {
        return message;
    }

    public String errorCode() {
        return errorCode;
    }

    public String createdAt() {
        return createdAt;
    }

    public String updatedAt() {
        return updatedAt;
    }

    public String completedAt() {
        return completedAt;
    }

    public Map<String, Object> raw() {
        return raw;
    }

    public boolean terminal() {
        return TERMINAL.contains(status);
    }

    public boolean succeeded() {
        return "succeeded".equals(status);
    }

    public boolean failed() {
        return "failed".equals(status);
    }

    public boolean canceled() {
        return "canceled".equals(status);
    }

    /** Whether the relay/router has durably ACKed the route for this operation. */
    public boolean routeAcked() {
        return Boolean.TRUE.equals(result.get("routeAcked"));
    }

    public String sessionId() {
        Object value = result.get("sessionId");
        if (value instanceof String text && !text.isEmpty()) {
            return text;
        }
        return null;
    }

    public List<Entrance> entrances() {
        Object rawEntrances = result.get("entrances");
        if (!(rawEntrances instanceof List<?> items)) {
            return List.of();
        }
        List<Entrance> entrances = new ArrayList<>();
        for (Object item : items) {
            entrances.add(Entrance.fromMapping(item));
        }
        return List.copyOf(entrances);
    }

    private static String stringify(Object value) {
        return value == null ? "" : String.valueOf(value);
    }

    private static String stringOrNull(Object value) {
        return value instanceof String text ? text : null;
    }
}
