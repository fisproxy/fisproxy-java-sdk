package org.fisproxy;

import java.time.Duration;

/**
 * Strongly-typed options for {@link Client#changeIp(ChangeIpOptions)} and
 * {@link Client#changeIpAsync(ChangeIpOptions)} ({@code POST /api/v1/sessions/change-ip}).
 */
public final class ChangeIpOptions {
    private final Boolean preserveNfa;
    private final String idempotencyKey;
    private final boolean wait;
    private final boolean waitRouteAck;
    private final double timeoutSeconds;
    private final double intervalSeconds;

    private ChangeIpOptions(Builder builder) {
        this.preserveNfa = builder.preserveNfa;
        this.idempotencyKey = builder.idempotencyKey;
        this.wait = builder.wait;
        this.waitRouteAck = builder.waitRouteAck;
        this.timeoutSeconds = builder.timeoutSeconds;
        this.intervalSeconds = builder.intervalSeconds;
    }

    public static Builder builder() {
        return new Builder();
    }

    public static ChangeIpOptions defaults() {
        return builder().build();
    }

    /** Whether to keep the current NFA account and only rotate the exit IP (non-Hypixel services only). */
    public Boolean preserveNfa() {
        return preserveNfa;
    }

    /** Optional {@code Idempotency-Key}; when omitted, the SDK generates a UUID. */
    public String idempotencyKey() {
        return idempotencyKey;
    }

    /** Whether to poll until the operation finishes (default {@code true}). */
    public boolean shouldWait() {
        return wait;
    }

    /** Whether to also wait for {@link Operation#routeAcked()} to become {@code true} (default {@code true}). */
    public boolean waitRouteAck() {
        return waitRouteAck;
    }

    public double timeoutSeconds() {
        return timeoutSeconds;
    }

    public double intervalSeconds() {
        return intervalSeconds;
    }

    public static final class Builder {
        private Boolean preserveNfa;
        private String idempotencyKey;
        private boolean wait = true;
        private boolean waitRouteAck = true;
        private double timeoutSeconds = 180.0;
        private double intervalSeconds = 1.0;

        private Builder() {
        }

        /**
         * Keep the current NFA account and only rotate the exit IP.
         *
         * <p>Only supported on non-Hypixel services; Hypixel returns HTTP 400
         * {@code HYPIXEL_PRESERVE_NFA_NOT_ALLOWED} if {@code true}.
         */
        public Builder preserveNfa(Boolean preserveNfa) {
            this.preserveNfa = preserveNfa;
            return this;
        }

        /** Custom {@code Idempotency-Key} header. Auto-generated UUID when omitted. */
        public Builder idempotencyKey(String idempotencyKey) {
            this.idempotencyKey = idempotencyKey;
            return this;
        }

        /** Whether to poll until completion (default {@code true}). */
        public Builder wait(boolean wait) {
            this.wait = wait;
            return this;
        }

        /** Whether to also wait until {@link Operation#routeAcked()} is {@code true} (default {@code true}). */
        public Builder waitRouteAck(boolean waitRouteAck) {
            this.waitRouteAck = waitRouteAck;
            return this;
        }

        /** Maximum total wait duration when {@code wait=true} (default 180 seconds). */
        public Builder timeout(Duration timeout) {
            if (timeout != null) {
                this.timeoutSeconds = timeout.toNanos() / 1_000_000_000.0;
            }
            return this;
        }

        /** Maximum total wait duration in seconds when {@code wait=true} (default 180). */
        public Builder timeoutSeconds(double timeoutSeconds) {
            this.timeoutSeconds = timeoutSeconds;
            return this;
        }

        /** Polling interval when {@code wait=true} (default 1 second). */
        public Builder interval(Duration interval) {
            if (interval != null) {
                this.intervalSeconds = interval.toNanos() / 1_000_000_000.0;
            }
            return this;
        }

        /** Polling interval in seconds when {@code wait=true} (default 1). */
        public Builder intervalSeconds(double intervalSeconds) {
            this.intervalSeconds = intervalSeconds;
            return this;
        }

        public ChangeIpOptions build() {
            return new ChangeIpOptions(this);
        }
    }
}
