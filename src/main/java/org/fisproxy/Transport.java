package org.fisproxy;

import java.util.Map;
import java.util.concurrent.CompletableFuture;

/**
 * HTTP transport. Tests inject a fake; production uses {@code java.net.http.HttpClient}.
 *
 * <p>Implementations that support non-blocking I/O may override
 * {@link #exchangeAsync(String, String, Map, byte[])}.
 */
@FunctionalInterface
public interface Transport {
    RawResponse exchange(String method, String url, Map<String, String> headers, byte[] body);

    /**
     * Asynchronous variant of {@link #exchange(String, String, Map, byte[])}.
     *
     * <p>The default implementation invokes {@link #exchange(String, String, Map, byte[])} synchronously
     * and wraps the result or exception in a completed {@link CompletableFuture}.
     */
    default CompletableFuture<RawResponse> exchangeAsync(
            String method, String url, Map<String, String> headers, byte[] body) {
        try {
            return CompletableFuture.completedFuture(exchange(method, url, headers, body));
        } catch (Throwable error) {
            return CompletableFuture.failedFuture(error);
        }
    }
}
