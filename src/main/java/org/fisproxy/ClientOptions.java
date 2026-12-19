package org.fisproxy;

import java.net.http.HttpClient;
import java.time.Duration;

/** Optional {@link Client} constructor settings. */
public final class ClientOptions {
    private final String baseUrl;
    private final String clientId;
    private final Duration timeout;
    private final String userAgent;
    private final HttpClient httpClient;
    private final Transport transport;

    private ClientOptions(Builder builder) {
        this.baseUrl = builder.baseUrl;
        this.clientId = builder.clientId;
        this.timeout = builder.timeout;
        this.userAgent = builder.userAgent;
        this.httpClient = builder.httpClient;
        this.transport = builder.transport;
    }

    public static Builder builder() {
        return new Builder();
    }

    public static ClientOptions defaults() {
        return builder().build();
    }

    public String baseUrl() {
        return baseUrl;
    }

    public String clientId() {
        return clientId;
    }

    public Duration timeout() {
        return timeout;
    }

    public String userAgent() {
        return userAgent;
    }

    /** Custom {@link HttpClient}, or {@code null} to let {@link Client} construct a default instance. */
    public HttpClient httpClient() {
        return httpClient;
    }

    public Transport transport() {
        return transport;
    }

    public static final class Builder {
        private String baseUrl;
        private String clientId;
        private Duration timeout;
        private String userAgent;
        private HttpClient httpClient;
        private Transport transport;

        private Builder() {
        }

        /** Override API base URL (default {@link Client#DEFAULT_BASE_URL}). */
        public Builder baseUrl(String baseUrl) {
            this.baseUrl = baseUrl;
            return this;
        }

        /** Stable process-level client ID matching {@code [A-Za-z0-9._~:-]{1,96}}. */
        public Builder clientId(String clientId) {
            this.clientId = clientId;
            return this;
        }

        /** Per-request HTTP timeout (default 30 seconds). */
        public Builder timeout(Duration timeout) {
            this.timeout = timeout;
            return this;
        }

        /** Custom {@code User-Agent} header. */
        public Builder userAgent(String userAgent) {
            this.userAgent = userAgent;
            return this;
        }

        /**
         * Supply a custom {@link HttpClient} (for example with custom proxy, SSLContext, or Executor).
         * Ignored when {@link #transport(Transport)} is also set.
         */
        public Builder httpClient(HttpClient httpClient) {
            this.httpClient = httpClient;
            return this;
        }

        /** Supply a custom {@link Transport} (primarily for testing or custom HTTP stacks). */
        public Builder transport(Transport transport) {
            this.transport = transport;
            return this;
        }

        public ClientOptions build() {
            return new ClientOptions(this);
        }
    }
}
