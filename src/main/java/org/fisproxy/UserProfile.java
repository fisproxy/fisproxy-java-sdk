package org.fisproxy;

import java.util.Map;
import org.fisproxy.internal.Hmac;
import org.fisproxy.internal.Json;

/** Profile from {@code GET /api/v1/me}. */
public final class UserProfile {
    private final String id;
    private final Long legacyAid;
    private final String username;
    private final String email;
    private final String status;
    private final Boolean autoNfa;
    private final String createdAt;
    private final Balances balances;
    private final SessionInfo session;
    private final NfaStock nfaStock;
    private final boolean trialAvailable;
    private final Map<String, Object> raw;

    public UserProfile(
            String id,
            String username,
            Balances balances,
            SessionInfo session,
            Map<String, Object> raw) {
        this(id, null, username, null, null, null, null, balances, session, null, false, raw);
    }

    public UserProfile(
            String id,
            Long legacyAid,
            String username,
            String email,
            String status,
            Boolean autoNfa,
            String createdAt,
            Balances balances,
            SessionInfo session,
            NfaStock nfaStock,
            boolean trialAvailable,
            Map<String, Object> raw) {
        this.id = id;
        this.legacyAid = legacyAid;
        this.username = username;
        this.email = email;
        this.status = status;
        this.autoNfa = autoNfa;
        this.createdAt = createdAt;
        this.balances = balances;
        this.session = session;
        this.nfaStock = nfaStock;
        this.trialAvailable = trialAvailable;
        this.raw = Json.freeze(raw);
    }

    public static UserProfile fromResponse(Map<String, Object> payload) {
        Object userValue = payload.get("user");
        if (!(userValue instanceof Map<?, ?> userMap)) {
            throw new IllegalArgumentException("missing user object");
        }
        Map<String, Object> user = Json.asObject(userMap);
        Object sessionValue = user.get("session");
        if (!(sessionValue instanceof Map<?, ?>)) {
            sessionValue = user.get("currentSession");
        }
        SessionInfo session = sessionValue instanceof Map<?, ?> ? SessionInfo.fromMapping(sessionValue) : null;
        NfaStock stock = null;
        boolean trialAvailable = false;
        if (payload.get("nfa") instanceof Map<?, ?> nfaMap) {
            Map<String, Object> nfa = Json.asObject(nfaMap);
            trialAvailable = Boolean.TRUE.equals(nfa.get("trialAvailable"));
            if (nfa.get("stock") instanceof Map<?, ?> stockMap) {
                stock = NfaStock.fromMapping(stockMap);
            }
        }
        Object autoNfaValue = user.get("autoNfa");
        return new UserProfile(
                stringify(user.get("id")),
                Hmac.asLong(user.get("legacyAid")),
                stringOrNull(user.get("username")),
                stringOrNull(user.get("email")),
                stringOrNull(user.get("status")),
                autoNfaValue instanceof Boolean bool ? bool : null,
                stringOrNull(user.get("createdAt")),
                Balances.fromMapping(user.get("balances")),
                session,
                stock,
                trialAvailable,
                payload);
    }

    public String id() {
        return id;
    }

    public Long legacyAid() {
        return legacyAid;
    }

    public String username() {
        return username;
    }

    public String email() {
        return email;
    }

    public String status() {
        return status;
    }

    /** User's default AutoNFA preference on the account, or {@code null} if omitted. */
    public Boolean autoNfa() {
        return autoNfa;
    }

    /** ISO-8601 account creation timestamp, or {@code null}. */
    public String createdAt() {
        return createdAt;
    }

    public Balances balances() {
        return balances;
    }

    /** Current active session summary, or {@code null} when idle. */
    public SessionInfo session() {
        return session;
    }

    /** Current NFA inventory summary reported by {@code GET /api/v1/me}, or {@code null}. */
    public NfaStock nfaStock() {
        return nfaStock;
    }

    /** Whether the user still has an AutoNFA trial available. */
    public boolean trialAvailable() {
        return trialAvailable;
    }

    public Map<String, Object> raw() {
        return raw;
    }

    private static String stringify(Object value) {
        return value == null ? "" : String.valueOf(value);
    }

    private static String stringOrNull(Object value) {
        return value instanceof String text ? text : null;
    }

    /** NFA stock counts reported in {@code GET /api/v1/me}. */
    public static final class NfaStock {
        private final int total;
        private final int available;
        private final int hypixelAvailable;

        public NfaStock(int total, int available, int hypixelAvailable) {
            this.total = total;
            this.available = available;
            this.hypixelAvailable = hypixelAvailable;
        }

        public static NfaStock fromMapping(Object value) {
            if (!(value instanceof Map<?, ?> map)) {
                throw new IllegalArgumentException("nfa.stock must be an object");
            }
            Map<String, Object> data = Json.asObject(map);
            Long total = Hmac.asLong(data.get("total"));
            Long available = Hmac.asLong(data.get("available"));
            Long hypixelAvailable = Hmac.asLong(data.get("hypixelAvailable"));
            return new NfaStock(
                    total == null ? 0 : Math.toIntExact(total),
                    available == null ? 0 : Math.toIntExact(available),
                    hypixelAvailable == null ? 0 : Math.toIntExact(hypixelAvailable));
        }

        public int total() {
            return total;
        }

        public int available() {
            return available;
        }

        public int hypixelAvailable() {
            return hypixelAvailable;
        }
    }
}
