package org.fisproxy;

import java.time.Duration;

/**
 * Strongly-typed options for {@link Client#start(StartOptions)} and
 * {@link Client#startAsync(StartOptions)} ({@code POST /api/v1/sessions/start}).
 *
 * <p>All fields are optional. By default {@code wait} is {@code true}, {@code timeout} is 180 seconds,
 * and {@code interval} is 1 second.
 */
public final class StartOptions {
    private final String serviceId;
    private final String target;
    private final Boolean autoNfa;
    private final String nfaItemId;
    private final String reuseNfaItemId;
    private final String nfaSource;
    private final String nfaSku;
    private final Boolean tryPreviousNfa;
    private final String personalMinecraftUuid;
    private final String idempotencyKey;
    private final boolean wait;
    private final double timeoutSeconds;
    private final double intervalSeconds;

    private StartOptions(Builder builder) {
        this.serviceId = builder.serviceId;
        this.target = builder.target;
        this.autoNfa = builder.autoNfa;
        this.nfaItemId = builder.nfaItemId;
        this.reuseNfaItemId = builder.reuseNfaItemId;
        this.nfaSource = builder.nfaSource;
        this.nfaSku = builder.nfaSku;
        this.tryPreviousNfa = builder.tryPreviousNfa;
        this.personalMinecraftUuid = builder.personalMinecraftUuid;
        this.idempotencyKey = builder.idempotencyKey;
        this.wait = builder.wait;
        this.timeoutSeconds = builder.timeoutSeconds;
        this.intervalSeconds = builder.intervalSeconds;
    }

    public static Builder builder() {
        return new Builder();
    }

    public static StartOptions defaults() {
        return builder().build();
    }

    /** Target service ID from {@link Client#services()}, or {@code null} for the default service. */
    public String serviceId() {
        return serviceId;
    }

    /** Upstream Minecraft server address (e.g. {@code mc.hypixel.net}), or {@code null} for service default. */
    public String target() {
        return target;
    }

    /** Whether to automatically allocate an NFA account for this session. */
    public Boolean autoNfa() {
        return autoNfa;
    }

    /** Legacy/internal field ignored on user-facing start paths. Prefer {@link #reuseNfaItemId()}. */
    public String nfaItemId() {
        return nfaItemId;
    }

    /** Opaque {@code selectionId} from {@link Client#previousNfa(PreviousNfaOptions)} to reuse at zero cost. */
    public String reuseNfaItemId() {
        return reuseNfaItemId;
    }

    /** Legacy/internal field ignored on user-facing start paths. */
    public String nfaSource() {
        return nfaSource;
    }

    /** Legacy/internal field ignored on user-facing start paths. */
    public String nfaSku() {
        return nfaSku;
    }

    /** Whether to try reusing the most recent reusable NFA for the target server at zero cost. */
    public Boolean tryPreviousNfa() {
        return tryPreviousNfa;
    }

    /** 32-character lowercase hex UUID of a bound personal Minecraft account (mutually exclusive with AutoNFA). */
    public String personalMinecraftUuid() {
        return personalMinecraftUuid;
    }

    /** Optional {@code Idempotency-Key}; when omitted, the SDK generates a UUID. */
    public String idempotencyKey() {
        return idempotencyKey;
    }

    /** Whether to poll the queued start operation until it reaches a terminal status. */
    public boolean shouldWait() {
        return wait;
    }

    public double timeoutSeconds() {
        return timeoutSeconds;
    }

    public double intervalSeconds() {
        return intervalSeconds;
    }

    public static final class Builder {
        private String serviceId;
        private String target;
        private Boolean autoNfa;
        private String nfaItemId;
        private String reuseNfaItemId;
        private String nfaSource;
        private String nfaSku;
        private Boolean tryPreviousNfa;
        private String personalMinecraftUuid;
        private String idempotencyKey;
        private boolean wait = true;
        private double timeoutSeconds = 180.0;
        private double intervalSeconds = 1.0;

        private Builder() {
        }

        /** Target service ID from {@link Client#services()}. Omit to use the server's default service. */
        public Builder serviceId(String serviceId) {
            this.serviceId = serviceId;
            return this;
        }

        /** Upstream Minecraft server address (for example {@code mc.hypixel.net}). */
        public Builder target(String target) {
            this.target = target;
            return this;
        }

        /**
         * Whether to automatically allocate an NFA account.
         *
         * <p>When {@code true}, the server pre-checks {@code nfa_coin} balance (accounting for trial /
         * non-Hypixel free quota) before queueing. Mutually exclusive with {@link #personalMinecraftUuid(String)}.
         */
        public Builder autoNfa(Boolean autoNfa) {
            this.autoNfa = autoNfa;
            return this;
        }

        /** Legacy/internal field; ignored on user-facing start paths. */
        public Builder nfaItemId(String nfaItemId) {
            this.nfaItemId = nfaItemId;
            return this;
        }

        /**
         * Reuse a specific previously used NFA account at zero NFA Coin cost.
         *
         * <p>Must be an opaque {@code selectionId} returned by {@link Client#previousNfa(PreviousNfaOptions)}
         * for the same target server.
         */
        public Builder reuseNfaItemId(String reuseNfaItemId) {
            this.reuseNfaItemId = reuseNfaItemId;
            return this;
        }

        /** Legacy/internal field; ignored on user-facing start paths. */
        public Builder nfaSource(String nfaSource) {
            this.nfaSource = nfaSource;
            return this;
        }

        /** Legacy/internal field; ignored on user-facing start paths. */
        public Builder nfaSku(String nfaSku) {
            this.nfaSku = nfaSku;
            return this;
        }

        /**
         * Try reusing the most recent still-reusable NFA account for the target server.
         *
         * <p>If a reusable account is found, no NFA Coin is deducted.
         */
        public Builder tryPreviousNfa(Boolean tryPreviousNfa) {
            this.tryPreviousNfa = tryPreviousNfa;
            return this;
        }

        /**
         * Use one of the user's bound personal Minecraft accounts (32-char lowercase hex UUID without dashes).
         *
         * <p>Mutually exclusive with {@link #autoNfa(Boolean)}.
         */
        public Builder personalMinecraftUuid(String personalMinecraftUuid) {
            this.personalMinecraftUuid = personalMinecraftUuid;
            return this;
        }

        /** Custom {@code Idempotency-Key} header. Auto-generated UUID when omitted. */
        public Builder idempotencyKey(String idempotencyKey) {
            this.idempotencyKey = idempotencyKey;
            return this;
        }

        /** Whether to poll until the operation finishes (default {@code true}). */
        public Builder wait(boolean wait) {
            this.wait = wait;
            return this;
        }

        /** Maximum wait duration when {@code wait=true} (default 180 seconds). */
        public Builder timeout(Duration timeout) {
            if (timeout != null) {
                this.timeoutSeconds = timeout.toNanos() / 1_000_000_000.0;
            }
            return this;
        }

        /** Maximum wait duration in seconds when {@code wait=true} (default 180). */
        public Builder timeoutSeconds(double timeoutSeconds) {
            this.timeoutSeconds = timeoutSeconds;
            return this;
        }

        /** Polling interval when {@code wait=true} (default 1 second, minimum effective 50ms). */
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

        public StartOptions build() {
            return new StartOptions(this);
        }
    }
}
