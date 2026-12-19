# fisproxy

Official Java SDK for the [FisProxy](https://fisproxy.org) user session API.

Create an API token on the signed-in **API** page. The plaintext is shown once. This client does not provide account sign-in.

Default endpoint: `https://api.fisproxy.org`. Request signing is handled by the SDK.

中文说明（含每个方法的调用方式、全部参数与返回字段）见 [README.zh-CN.md](README.zh-CN.md).

## Install

Java 17+. No third-party runtime dependencies.

Git:

```bash
git clone https://github.com/fisproxy/fisproxy-java-sdk.git
cd fisproxy-java-sdk
mvn -DskipTests install
```

```xml
<dependency>
  <groupId>org.fisproxy</groupId>
  <artifactId>fisproxy</artifactId>
  <version>0.1.0</version>
</dependency>
```

JitPack (installs from this repository):

```xml
<repositories>
  <repository>
    <id>jitpack.io</id>
    <url>https://jitpack.io</url>
  </repository>
</repositories>
<dependency>
  <groupId>com.github.fisproxy</groupId>
  <artifactId>fisproxy-java-sdk</artifactId>
  <version>v0.1.0</version>
</dependency>
```

Gradle:

```gradle
repositories { maven { url 'https://jitpack.io' } }
implementation 'com.github.fisproxy:fisproxy-java-sdk:v0.1.0'
```

## Quick start

```java
import java.time.Duration;
import org.fisproxy.Client;
import org.fisproxy.Operation;
import org.fisproxy.SessionStatus;
import org.fisproxy.StartOptions;
import org.fisproxy.UserProfile;

try (Client client = Client.fromEnv()) { // FISPROXY_API_TOKEN
    UserProfile me = client.me();
    System.out.println(me.balances().servicePoint()); // decimal string, not float

    Operation operation = client.start(StartOptions.builder()
            .target("mc.hypixel.net")
            .autoNfa(true)
            .timeout(Duration.ofSeconds(180))
            .build());
    SessionStatus status = client.status();
    System.out.println(status.address()); // {sessionId}.{host}

    client.stop();
}
```

## Async (`CompletableFuture`) & Cancellation

Every method has a non-blocking `*Async` counterpart backed by `java.net.http.HttpClient#sendAsync` and a daemon polling scheduler (no `Thread.sleep`). Calling `future.cancel(true)` immediately cancels the in-flight HTTP request or polling timer:

```java
CompletableFuture<Operation> startFuture = client.startAsync(StartOptions.builder()
        .target("mc.hypixel.net")
        .autoNfa(true)
        .build());

// Cancel at any time without interrupting a worker thread:
// startFuture.cancel(true);

startFuture.thenCompose(op -> client.statusAsync())
        .thenAccept(status -> System.out.println(status.address()));
```

Custom `HttpClient` instances (proxy, SSLContext, Executor) can be passed via `ClientOptions.builder().httpClient(customHttpClient)`.

Environment:

| Variable | Meaning |
|---|---|
| `FISPROXY_API_TOKEN` | Bearer token from the API page |
| `FISPROXY_API_BASE` | Override API host. Default `https://api.fisproxy.org` |
| `FISPROXY_CLIENT_ID` | Optional stable process id (`[A-Za-z0-9._~:-]{1,96}`) |

`service_point`, `nfa_coin`, service `rate`, and stop `deduction` are decimal strings. Do not convert them to floats.

## Methods

| Sync | Async | Returns / Notes |
|---|---|---|
| `me()` | `meAsync()` | `UserProfile` (profile, decimal `balances`, `SessionInfo`, `NfaStock`) |
| `services()` | `servicesAsync()` | `List<ServiceInfo>` for `StartOptions.serviceId(...)` |
| `status()` | `statusAsync()` | `SessionStatus` (`running`, `SessionInfo`, `address`, `List<Entrance>`) |
| `entrances(serviceId)` | `entrancesAsync(serviceId)` | `List<Entrance>` (`host` before start; `{sessionId}.{host}` after) |
| `previousNfa(PreviousNfaOptions)` | `previousNfaAsync(...)` | `PreviousNfaPage` of reusable NFAs for `StartOptions.reuseNfaItemId(...)` |
| `start(StartOptions)` | `startAsync(...)` | `Operation`. `wait=true` (default) polls until terminal status |
| `changeIp(ChangeIpOptions)` | `changeIpAsync(...)` | `Operation`. Supports `preserveNfa` (non-Hypixel) and single-budget `waitRouteAck` |
| `stop()` | `stopAsync()` | `StopResult` (`duration`, decimal `deduction`, `SessionInfo`) |
| `getOperation` / `listOperations` / `cancelOperation` / `waitOperation` | `*Async` | Follow and filter async operations (`OperationStatus`, `OperationKind`) |

`start` / `changeIp` send an `Idempotency-Key` automatically. Conflicts throw `ConflictException` with a typed `existingOperation()` (`Operation`).

`StartOptions` fields (all optional): `serviceId`, `target`, `autoNfa`, `reuseNfaItemId`, `tryPreviousNfa`, `personalMinecraftUuid`, `idempotencyKey`, `wait`, `timeout` / `timeoutSeconds`, `interval` / `intervalSeconds`.

The Minecraft connect string is `status.address()` / `status.entrances().get(i).address()`. Change-ip rotates the exit; the entrance usually stays.

## Example

See [`examples/SessionExample.java`](examples/SessionExample.java).

```bash
export FISPROXY_API_TOKEN=...
mvn -q -DskipTests package
javac -cp target/fisproxy-0.1.0.jar examples/SessionExample.java
java -cp target/fisproxy-0.1.0.jar:examples SessionExample
```

## Errors

- `AuthException` — token revoked, banned, or unauthorized
- `AdmissionException` — the API rejected this request; transient cases are retried once
- `ConflictException` — another operation is already running (409)
- `OperationFailedException` — async start / change-ip ended `failed` or `canceled`
- `OperationTimeoutException` — polling deadline
- `TransportException` — network failure or interruption (preserves `getCause()`)

## License

MIT
