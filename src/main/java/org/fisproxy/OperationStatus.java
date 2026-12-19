package org.fisproxy;

import java.util.Locale;

/** Known values for {@link Operation#status()} and {@link Operation#displayStatus()}. */
public enum OperationStatus {
    QUEUED("queued"),
    WAITING("waiting"),
    RUNNING("running"),
    SUCCEEDED("succeeded"),
    FAILED("failed"),
    CANCEL_REQUESTED("cancel_requested"),
    CANCELED("canceled");

    private final String value;

    OperationStatus(String value) {
        this.value = value;
    }

    /** Wire string value accepted and returned by the API. */
    public String value() {
        return value;
    }

    /** Returns the matching enum constant, or {@code null} if unknown or null. */
    public static OperationStatus fromValue(String value) {
        if (value == null || value.isEmpty()) {
            return null;
        }
        String normalized = value.toLowerCase(Locale.ROOT);
        for (OperationStatus item : values()) {
            if (item.value.equals(normalized)) {
                return item;
            }
        }
        return null;
    }

    /** Whether this status is terminal (no further state transitions). */
    public boolean isTerminal() {
        return this == SUCCEEDED || this == FAILED || this == CANCELED;
    }
}
