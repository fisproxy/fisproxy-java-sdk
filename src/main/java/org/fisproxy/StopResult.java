package org.fisproxy;

import java.util.Map;
import org.fisproxy.internal.Hmac;
import org.fisproxy.internal.Json;

/** Settlement from {@code POST /api/v1/sessions/stop}. */
public final class StopResult {
    private final int duration;
    private final String deduction;
    private final SessionInfo session;
    private final int canceledOperations;
    private final Map<String, Object> raw;

    public StopResult(
            int duration,
            String deduction,
            SessionInfo session,
            int canceledOperations,
            Map<String, Object> raw) {
        this.duration = duration;
        this.deduction = deduction;
        this.session = session;
        this.canceledOperations = canceledOperations;
        this.raw = Json.freeze(raw);
    }

    public static StopResult fromResponse(Map<String, Object> payload) {
        Object durationValue = payload.get("duration");
        long duration = durationValue == null ? 0L : requireInt(durationValue, "duration");
        Object sessionValue = payload.get("session");
        Object canceledValue = payload.get("canceledOperations");
        long canceled = canceledValue == null ? 0L : requireInt(canceledValue, "canceledOperations");
        Object deduction = payload.get("deduction");
        return new StopResult(
                Math.toIntExact(duration),
                DecimalStrings.decimalStr(deduction == null ? 0 : deduction),
                sessionValue instanceof Map<?, ?> ? SessionInfo.fromMapping(sessionValue) : null,
                Math.toIntExact(canceled),
                payload);
    }

    /** Billed duration in minutes. */
    public int duration() {
        return duration;
    }

    /** Deducted amount as a decimal string (do not convert to floating point). */
    public String deduction() {
        return deduction;
    }

    /** Snapshot of the session before stopping, or {@code null} if only queued operations were canceled. */
    public SessionInfo session() {
        return session;
    }

    /** Number of in-flight operations canceled by this stop request. */
    public int canceledOperations() {
        return canceledOperations;
    }

    public Map<String, Object> raw() {
        return raw;
    }

    private static long requireInt(Object value, String field) {
        Long parsed = Hmac.asLong(value);
        if (parsed == null) {
            throw new IllegalArgumentException(field + " must be an integer");
        }
        return parsed;
    }
}
