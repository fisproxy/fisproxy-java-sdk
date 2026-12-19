package org.fisproxy;

/** Query filters for {@link Client#listOperations(ListOperationsOptions)} ({@code GET /api/v1/operations}). */
public final class ListOperationsOptions {
    private final String status;
    private final String displayStatus;
    private final String kind;
    private final String resourceKey;
    private final Integer limit;

    private ListOperationsOptions(Builder builder) {
        this.status = builder.status;
        this.displayStatus = builder.displayStatus;
        this.kind = builder.kind;
        this.resourceKey = builder.resourceKey;
        this.limit = builder.limit;
    }

    public static Builder builder() {
        return new Builder();
    }

    public static ListOperationsOptions defaults() {
        return builder().build();
    }

    public String status() {
        return status;
    }

    public String displayStatus() {
        return displayStatus;
    }

    public String kind() {
        return kind;
    }

    public String resourceKey() {
        return resourceKey;
    }

    public Integer limit() {
        return limit;
    }

    public static final class Builder {
        private String status;
        private String displayStatus;
        private String kind;
        private String resourceKey;
        private Integer limit;

        private Builder() {
        }

        /** Filter by internal operation status. */
        public Builder status(OperationStatus status) {
            this.status = status == null ? null : status.value();
            return this;
        }

        /** Filter by internal operation status wire string. */
        public Builder status(String status) {
            this.status = status;
            return this;
        }

        /** Filter by user-visible display status (user-caused failures map to {@code canceled}). */
        public Builder displayStatus(OperationStatus displayStatus) {
            this.displayStatus = displayStatus == null ? null : displayStatus.value();
            return this;
        }

        /** Filter by user-visible display status wire string. */
        public Builder displayStatus(String displayStatus) {
            this.displayStatus = displayStatus;
            return this;
        }

        /** Filter by operation kind. */
        public Builder kind(OperationKind kind) {
            this.kind = kind == null ? null : kind.value();
            return this;
        }

        /** Filter by operation kind wire string. */
        public Builder kind(String kind) {
            this.kind = kind;
            return this;
        }

        /** Filter by operation resource key. */
        public Builder resourceKey(String resourceKey) {
            this.resourceKey = resourceKey;
            return this;
        }

        /** Maximum number of operations to return. */
        public Builder limit(Integer limit) {
            this.limit = limit;
            return this;
        }

        public ListOperationsOptions build() {
            return new ListOperationsOptions(this);
        }
    }
}
