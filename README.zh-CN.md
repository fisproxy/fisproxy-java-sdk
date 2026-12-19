# fisproxy

[FisProxy](https://fisproxy.org) 用户会话接口的官方 Java SDK。

在已登录的用户中心 **API** 页创建令牌，明文仅显示一次。本客户端不提供账号登录。

默认接入点：`https://api.fisproxy.org`。请求签名由 SDK 自动完成。

英文说明见 [README.md](README.md)。

## 安装

需要 Java 17 或更高版本，无第三方运行时依赖。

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

也可经 [JitPack](https://jitpack.io) 引用本仓库：

```xml
<dependency>
  <groupId>com.github.fisproxy</groupId>
  <artifactId>fisproxy-java-sdk</artifactId>
  <version>v0.1.0</version>
</dependency>
```

```java
import org.fisproxy.Client;

Client client = Client.fromEnv(); // 读取环境变量 FISPROXY_API_TOKEN
```

也可直接传入令牌或自定义 `HttpClient`（例如代理、SSLContext、线程池）：

```java
Client client = new Client("fp_...", ClientOptions.builder()
        .timeout(Duration.ofSeconds(15))
        .httpClient(customHttpClient)
        .build());
```

| 环境变量 | 说明 |
|---|---|
| `FISPROXY_API_TOKEN` | 必填。用户中心 API 页签发的 Bearer 令牌 |
| `FISPROXY_API_BASE` | 可选。默认 `https://api.fisproxy.org` |
| `FISPROXY_CLIENT_ID` | 可选。进程内稳定的客户端标识，须匹配 `[A-Za-z0-9._~:-]{1,96}` |

`service_point`、`nfa_coin`、服务费率 `rate` 以及停止计费时的 `deduction` 均为十进制字符串，请勿转换为浮点数。

完整示例见 [`examples/SessionExample.java`](examples/SessionExample.java)。

---

## 异步调用与取消（`CompletableFuture`）

所有接口均提供阻塞方法与 `*Async()` 非阻塞方法（基于 `java.net.http.HttpClient#sendAsync` 与守护定时轮询，无 `Thread.sleep` 阻塞）：

- `meAsync()`、`servicesAsync()`、`statusAsync()`、`entrancesAsync(...)`、`previousNfaAsync(...)`
- `startAsync(...)`、`changeIpAsync(...)`、`stopAsync()`
- `getOperationAsync(...)`、`listOperationsAsync(...)`、`cancelOperationAsync(...)`、`waitOperationAsync(...)`
- `requestAsync(...)`

对返回的 `CompletableFuture` 调用 `future.cancel(true)` 会立即取消正在进行的 HTTP 请求或轮询定时器，无需依赖 `Thread.interrupt()`：

```java
CompletableFuture<Operation> future = client.startAsync(StartOptions.builder()
        .target("mc.hypixel.net")
        .autoNfa(true)
        .timeout(Duration.ofSeconds(120))
        .build());

// 需要时可随时取消在途 HTTP 请求或轮询等待
// future.cancel(true);

future.thenCompose(op -> client.statusAsync())
        .thenAccept(status -> System.out.println(status.address()))
        .exceptionally(err -> {
            Throwable cause = err instanceof CompletionException ? err.getCause() : err;
            System.err.println(cause.getMessage());
            return null;
        });
```

并发发起多个 `*Async()` 请求时，若当前无有效 admission，SDK 会自动合并为单次 `POST /api/v1/auth/admission` 交换，且不在锁内执行网络 I/O。

---

## `me()` / `meAsync()` — 查询当前账户

对应 `GET /api/v1/me`。

```java
UserProfile profile = client.me();
```

### 返回 `UserProfile`

| 方法 | 类型 | 说明 |
|---|---|---|
| `id()` | `String` | 用户 ID |
| `legacyAid()` | `Long` | 旧版数字 ID；缺失时为 `null` |
| `username()` | `String` | 用户名；缺失时为 `null` |
| `email()` | `String` | 邮箱；缺失时为 `null` |
| `status()` | `String` | 账户状态（如 `normal`） |
| `autoNfa()` | `Boolean` | 账户默认 AutoNFA 偏好 |
| `createdAt()` | `String` | 创建时间（ISO 8601） |
| `balances()` | `Balances` | `servicePoint()`、`nfaCoin()`、`subscriptionPass()`（十进制字符串） |
| `session()` | `SessionInfo` | 当前会话摘要；无会话时为 `null` |
| `nfaStock()` | `UserProfile.NfaStock` | `total()`、`available()`、`hypixelAvailable()` |
| `trialAvailable()` | `boolean` | 是否仍有 AutoNFA 试用资格 |
| `raw()` | `Map<String, Object>` | 完整 JSON 响应（深层不可变） |

`SessionInfo` 主要方法：`id()`、`sessionId()`（连接地址前缀）、`userId()`、`serviceId()`、`state()`、`target()`、`accountMode()`、`player()`、`trafficBytes()`（双方向游戏载荷字节）、`startedAt()`、`billingStartedAt()`、`endedAt()`、`nfa()`、`raw()`。接口不返回落地 IP。

---

## `services()` / `servicesAsync()` — 列出可用服务

对应 `GET /api/v1/me/services`。

```java
for (ServiceInfo service : client.services()) {
    System.out.println(service.id() + " " + service.name() + " access=" + service.hasAccess());
}
```

### 返回 `List<ServiceInfo>`

| 方法 | 类型 | 说明 |
|---|---|---|
| `id()` | `String` | 服务 ID，用于 `StartOptions.builder().serviceId(...)` 与 `entrances(...)` |
| `name()` / `alias()` / `description()` | `String` | 展示名称、别名与说明 |
| `type()` / `target()` / `targetMode()` | `String` | 服务类型、默认目标与目标模式 |
| `targets()` | `List<ServiceTarget>` | 预设目标列表（`id()`、`name()`、`endpoint()`） |
| `targetBlacklist()` | `List<String>` | 目标黑名单 |
| `rate()` | `String` | 费率（十进制字符串） |
| `enabled()` / `allowAutoNfa()` | `boolean` | 是否启用 / 是否允许 AutoNFA |
| `entranceCount()` | `int` | 可见入口数量 |
| `hasAccess()` / `accessReason()` / `subscriptionActive()` | `boolean` / `String` | 当前用户是否有权启动及原因 |
| `raw()` | `Map<String, Object>` | 完整 JSON 对象 |

---

## `status()` / `statusAsync()` — 查询会话与连接入口

对应 `GET /api/v1/sessions/status`。

```java
SessionStatus status = client.status();
if (status.running()) {
    System.out.println(status.address());
}
```

### 返回 `SessionStatus`

| 方法 | 类型 | 说明 |
|---|---|---|
| `running()` | `boolean` | 当前是否存在会话 |
| `session()` | `SessionInfo` | 会话摘要；未运行时为 `null` |
| `address()` | `String` | 主连接地址（`{sessionId}.{host}`） |
| `entrance()` | `String` | 与 `address()` 相同 |
| `entrances()` | `List<Entrance>` | 全部可用入口 |
| `raw()` | `Map<String, Object>` | 完整 JSON 响应 |

Minecraft 请连接 `status.address()`（或 `entrances().get(i).address()`），与加速页复制的字符串相同。更换出口 IP 后入口通常不变。

---

## `entrances(serviceId)` / `entrancesAsync(serviceId)` — 按服务查询入口

对应 `GET /api/v1/me/entrances?serviceId=`。

```java
List<Entrance> entrances = client.entrances("us.hypixel");
```

未指定 `serviceId` 时，服务端默认查询 `default` 服务。服务不可见时返回 404。返回 `List<Entrance>`（`id()`、`name()`、`host()`、`address()`、`raw()`）。若当前已有会话，`address()` 会带上会话号前缀。

---

## `previousNfa(...)` / `previousNfaAsync(...)` — 查询可复用历史 NFA

对应 `GET /api/v1/me/previous-nfa`。用于零价复用之前使用过且仍归属当前用户的 NFA 账号。

```java
PreviousNfaPage page = client.previousNfa(PreviousNfaOptions.builder()
        .target("mc.hypixel.net")
        .limit(20)
        .build());
page.items().stream()
        .filter(PreviousNfaPage.PreviousNfaItem::reusable)
        .findFirst()
        .ifPresent(item -> client.start(StartOptions.builder()
                .target("mc.hypixel.net")
                .reuseNfaItemId(item.selectionId())
                .build()));
```

省略 `target` 时查询 Hypixel 历史。分页使用 `page.nextCursor()` 传入 `PreviousNfaOptions.builder().cursor(...)`。

---

## `start(...)` / `startAsync(...)` — 开始计费

对应 `POST /api/v1/sessions/start`。HTTP **202**，不会立即接通。

```java
Operation operation = client.start(StartOptions.builder()
        .serviceId("us.hypixel")
        .target("mc.hypixel.net")
        .autoNfa(true)
        .wait(true)
        .timeout(Duration.ofSeconds(180))
        .interval(Duration.ofSeconds(1))
        .build());
```

`client.start()` 与默认 `wait=true` 等价。

### `StartOptions` 参数（均为可选）

| Builder 方法 | 类型 | 说明 |
|---|---|---|
| `serviceId` | `String` | 服务 ID，来自 `services()`；缺省使用服务端默认服务 |
| `target` | `String` | 上游目标服务器地址，例如 `mc.hypixel.net` |
| `autoNfa` | `Boolean` | 是否自动分配 NFA 账号（服务端会在入队前校验 `nfa_coin` / 试用 / 非 Hypixel 免费额度；与 `personalMinecraftUuid` 互斥） |
| `reuseNfaItemId` | `String` | 零价复用指定历史 NFA；值必须来自 `previousNfa(...)` 返回的 `selectionId`，且与目标服务器一致 |
| `tryPreviousNfa` | `Boolean` | 尝试自动复用当前目标上最近一个仍可用的历史 NFA，复用成功时不扣 NFA Coin |
| `personalMinecraftUuid` | `String` | 使用已绑定的个人 Minecraft 账号（32 位小写无连字符十六进制 UUID，与 `autoNfa` 互斥） |
| `idempotencyKey` | `String` | 幂等键；缺省由 SDK 自动生成 UUID |
| `wait` | `boolean` | 默认 `true`，轮询至操作结束 |
| `timeout` / `timeoutSeconds` | `Duration` / `double` | 等待超时，默认 `180` 秒 |
| `interval` / `intervalSeconds` | `Duration` / `double` | 轮询间隔，默认 `1` 秒（最小有效间隔 50ms） |

> 注：`nfaItemId`、`nfaSource`、`nfaSku` 仅为兼容旧版保留，在用户侧启动路径上会被服务端忽略。

`wait=false` 时立即返回排队中的 `Operation`。`wait=true` 且操作失败或取消时抛出 `OperationFailedException`。已有冲突操作时抛出 `ConflictException`，`existingOperation()` 返回强类型 `Operation`。

---

## `changeIp(...)` / `changeIpAsync(...)` — 更换出口 IP

对应 `POST /api/v1/sessions/change-ip`。HTTP **202**。

```java
Operation operation = client.changeIp(ChangeIpOptions.builder()
        .preserveNfa(false)
        .wait(true)
        .waitRouteAck(true)
        .build());
System.out.println(operation.routeAcked());
```

### `ChangeIpOptions` 参数（均为可选）

| Builder 方法 | 类型 | 说明 |
|---|---|---|
| `preserveNfa` | `Boolean` | 是否保留当前 NFA 账号仅更换出口 IP（仅非 Hypixel 服务支持；Hypixel 传 `true` 会返回 400 `HYPIXEL_PRESERVE_NFA_NOT_ALLOWED`） |
| `idempotencyKey` | `String` | 幂等键；缺省由 SDK 生成 |
| `wait` | `boolean` | 默认 `true`，等待操作结束 |
| `waitRouteAck` | `boolean` | 默认 `true`，操作成功后在同一次超时预算内继续等待 `routeAcked == true` |
| `timeout` / `timeoutSeconds` | `Duration` / `double` | 总等待超时，默认 `180` 秒 |
| `interval` / `intervalSeconds` | `Duration` / `double` | 轮询间隔，默认 `1` 秒 |

---

## `stop()` / `stopAsync()` — 停止计费

对应 `POST /api/v1/sessions/stop`。HTTP **200**，返回结算结果。

```java
StopResult stopped = client.stop();
System.out.println(stopped.duration() + " " + stopped.deduction());
```

### 返回 `StopResult`

| 方法 | 类型 | 说明 |
|---|---|---|
| `duration()` | `int` | 计费时长（分钟） |
| `deduction()` | `String` | 扣费金额，十进制字符串 |
| `session()` | `SessionInfo` | 停止前的会话快照；若仅取消了排队中操作则为 `null` |
| `canceledOperations()` | `int` | 一并取消的未完成操作数 |
| `raw()` | `Map<String, Object>` | 完整 JSON 响应 |

---

## 异步操作跟踪

`start` 与 `changeIp` 返回 `Operation`（包含 `id()`、`kind()` / `kindEnum()`、`status()` / `statusEnum()`、`displayStatus()` / `displayStatusEnum()`、`failureSeverity()`、`progressPhase()`、`routeAcked()`、`sessionId()`、`entrances()`、`createdAt()`、`updatedAt()`、`completedAt()`、`result()`、`raw()`）。

```java
Operation op = client.getOperation("op-…");
op = client.waitOperation("op-…", WaitOptions.builder()
        .timeout(Duration.ofSeconds(180))
        .interval(Duration.ofSeconds(1))
        .build());
client.cancelOperation("op-…");
client.listOperations(ListOperationsOptions.builder()
        .status(OperationStatus.RUNNING)
        .displayStatus(OperationStatus.RUNNING)
        .kind(OperationKind.SESSION_START)
        .limit(20)
        .build());
```

`waitOperation` / `waitOperationAsync` 在 `failed` 或 `canceled` 时抛出/完成为 `OperationFailedException`。

---

## 异常

| 异常 | 说明 |
|---|---|
| `AuthException` | 令牌无效、已吊销或账户被封禁 |
| `AdmissionException` | 请求未被接受；短暂失败会由 SDK 自动重试一次 |
| `ConflictException` | 已有冲突操作（HTTP 409），见 `existingOperation()`（`Operation`） |
| `OperationFailedException` | 异步操作以 `failed` 或 `canceled` 结束，见 `operation()` |
| `OperationTimeoutException` | 等待操作超时，见 `operationId()` 与 `last()` |
| `TransportException` | 网络错误或线程中断（保留底层 `getCause()`） |

---

## 许可证

MIT
