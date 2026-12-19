package org.fisproxy;

import java.util.Locale;

/** Known values for {@link Operation#kind()}. */
public enum OperationKind {
    SESSION_START("session.start"),
    SESSION_CHANGE_IP("session.change_ip"),
    LIQUIDPROXY_GET("liquidproxy.get"),
    LIQUIDPROXY_DROP("liquidproxy.drop");

    private final String value;

    OperationKind(String value) {
        this.value = value;
    }

    /** Wire string value accepted and returned by the API. */
    public String value() {
        return value;
    }

    /** Returns the matching enum constant, or {@code null} if unknown or null. */
    public static OperationKind fromValue(String value) {
        if (value == null || value.isEmpty()) {
            return null;
        }
        String normalized = value.toLowerCase(Locale.ROOT);
        for (OperationKind item : values()) {
            if (item.value.equals(normalized)) {
                return item;
            }
        }
        return null;
    }
}
