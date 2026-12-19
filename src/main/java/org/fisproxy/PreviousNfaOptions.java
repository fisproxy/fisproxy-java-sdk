package org.fisproxy;

/** Query options for {@link Client#previousNfa(PreviousNfaOptions)} ({@code GET /api/v1/me/previous-nfa}). */
public final class PreviousNfaOptions {
    private final String target;
    private final String cursor;
    private final Integer limit;

    private PreviousNfaOptions(Builder builder) {
        this.target = builder.target;
        this.cursor = builder.cursor;
        this.limit = builder.limit;
    }

    public static Builder builder() {
        return new Builder();
    }

    public static PreviousNfaOptions defaults() {
        return builder().build();
    }

    /** Target server address; omit for Hypixel history. */
    public String target() {
        return target;
    }

    /** Pagination cursor from {@link PreviousNfaPage#nextCursor()}. */
    public String cursor() {
        return cursor;
    }

    /** Page size limit (1 to 50). */
    public Integer limit() {
        return limit;
    }

    public static final class Builder {
        private String target;
        private String cursor;
        private Integer limit;

        private Builder() {
        }

        /** Target server address (e.g. {@code mc.hypixel.net}). Omit to query Hypixel history. */
        public Builder target(String target) {
            this.target = target;
            return this;
        }

        /** Pagination cursor from a previous {@link PreviousNfaPage#nextCursor()}. */
        public Builder cursor(String cursor) {
            this.cursor = cursor;
            return this;
        }

        /** Maximum number of items per page (server clamps to 1..50). */
        public Builder limit(Integer limit) {
            this.limit = limit;
            return this;
        }

        public PreviousNfaOptions build() {
            return new PreviousNfaOptions(this);
        }
    }
}
