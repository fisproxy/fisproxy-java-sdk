package org.fisproxy;

import java.util.Map;
import org.fisproxy.internal.Hmac;
import org.fisproxy.internal.Json;

/**
 * Strongly-typed session summary returned by {@code GET /api/v1/me},
 * {@code GET /api/v1/sessions/status}, and {@code POST /api/v1/sessions/stop}.
 *
 * <p>Exit / landing IP addresses are intentionally never exposed by the user API.
 */
public final class SessionInfo {
    private final String id;
    private final String sessionId;
    private final String userId;
    private final String serviceId;
    private final String state;
    private final String target;
    private final String accountMode;
    private final String player;
    private final Long trafficBytes;
    private final String startedAt;
    private final String billingStartedAt;
    private final String endedAt;
    private final SessionNfa nfa;
    private final Map<String, Object> raw;

    public SessionInfo(
            String id,
            String sessionId,
            String userId,
            String serviceId,
            String state,
            String target,
            String accountMode,
            String player,
            Long trafficBytes,
            String startedAt,
            String billingStartedAt,
            String endedAt,
            SessionNfa nfa,
            Map<String, Object> raw) {
        this.id = id;
        this.sessionId = sessionId;
        this.userId = userId;
        this.serviceId = serviceId;
        this.state = state;
        this.target = target;
        this.accountMode = accountMode;
        this.player = player;
        this.trafficBytes = trafficBytes;
        this.startedAt = startedAt;
        this.billingStartedAt = billingStartedAt;
        this.endedAt = endedAt;
        this.nfa = nfa;
        this.raw = Json.freeze(raw);
    }

    public static SessionInfo fromMapping(Object value) {
        if (!(value instanceof Map<?, ?> map)) {
            throw new IllegalArgumentException("session must be an object");
        }
        Map<String, Object> data = Json.asObject(map);
        String sessionId = stringOrNull(data.get("sessionId"));
        if (sessionId == null) {
            sessionId = stringOrNull(data.get("legacySessionId"));
        }
        Object nfaValue = data.get("nfa");
        SessionNfa nfa = nfaValue instanceof Map<?, ?> ? SessionNfa.fromMapping(nfaValue) : null;
        return new SessionInfo(
                stringOrNull(data.get("id")),
                sessionId,
                stringOrNull(data.get("userId")),
                stringOrNull(data.get("serviceId")),
                stringOrNull(data.get("state")),
                stringOrNull(data.get("target")),
                stringOrNull(data.get("accountMode")),
                stringOrNull(data.get("player")),
                Hmac.asLong(data.get("trafficBytes")),
                stringOrNull(data.get("startedAt")),
                stringOrNull(data.get("billingStartedAt")),
                stringOrNull(data.get("endedAt")),
                nfa,
                data);
    }

    /** Internal session UUID. */
    public String id() {
        return id;
    }

    /** Public session number used as the connection hostname prefix ({@code {sessionId}.{host}}). */
    public String sessionId() {
        return sessionId;
    }

    /** Owning user ID. */
    public String userId() {
        return userId;
    }

    /** Service ID for this session. */
    public String serviceId() {
        return serviceId;
    }

    /** Session lifecycle state, e.g. {@code starting}, {@code running}, {@code rotating_ip}, {@code stopped}. */
    public String state() {
        return state;
    }

    /** Upstream Minecraft server address (e.g. {@code mc.hypixel.net}). */
    public String target() {
        return target;
    }

    /** Account mode, e.g. {@code nfa}, {@code personal_minecraft}, or {@code standard}. */
    public String accountMode() {
        return accountMode;
    }

    /** Last observed Minecraft player name, or {@code null} if not joined yet. */
    public String player() {
        return player;
    }

    /** Cumulative game-payload bytes across both directions (not NIC RX+TX), or {@code null}. */
    public Long trafficBytes() {
        return trafficBytes;
    }

    /** ISO-8601 creation timestamp. */
    public String startedAt() {
        return startedAt;
    }

    /** ISO-8601 billing start timestamp, or {@code null} before route ACK. */
    public String billingStartedAt() {
        return billingStartedAt;
    }

    /** ISO-8601 end timestamp, or {@code null} while active. */
    public String endedAt() {
        return endedAt;
    }

    /** Attached NFA account summary, or {@code null} if not using AutoNFA. */
    public SessionNfa nfa() {
        return nfa;
    }

    /** Full raw JSON object for forward compatibility with new fields. */
    public Map<String, Object> raw() {
        return raw;
    }

    private static String stringOrNull(Object value) {
        return value instanceof String text ? text : null;
    }

    /** NFA metadata attached to an active or stopped session. */
    public static final class SessionNfa {
        private final String coinCost;
        private final String playerName;
        private final String sourceRef;
        private final boolean refunded;
        private final String refundedAt;
        private final String banType;
        private final Map<String, Object> raw;

        public SessionNfa(
                String coinCost,
                String playerName,
                String sourceRef,
                boolean refunded,
                String refundedAt,
                String banType,
                Map<String, Object> raw) {
            this.coinCost = coinCost;
            this.playerName = playerName;
            this.sourceRef = sourceRef;
            this.refunded = refunded;
            this.refundedAt = refundedAt;
            this.banType = banType;
            this.raw = Json.freeze(raw);
        }

        public static SessionNfa fromMapping(Object value) {
            if (!(value instanceof Map<?, ?> map)) {
                throw new IllegalArgumentException("session.nfa must be an object");
            }
            Map<String, Object> data = Json.asObject(map);
            Object cost = data.get("coinCost");
            return new SessionNfa(
                    cost == null ? null : DecimalStrings.decimalStr(cost),
                    stringOrNull(data.get("playerName")),
                    stringOrNull(data.get("sourceRef")),
                    Boolean.TRUE.equals(data.get("refunded")),
                    stringOrNull(data.get("refundedAt")),
                    stringOrNull(data.get("banType")),
                    data);
        }

        /** NFA Coin cost as a decimal string (do not convert to floating point), or {@code null}. */
        public String coinCost() {
            return coinCost;
        }

        public String playerName() {
            return playerName;
        }

        public String sourceRef() {
            return sourceRef;
        }

        public boolean refunded() {
            return refunded;
        }

        public String refundedAt() {
            return refundedAt;
        }

        public String banType() {
            return banType;
        }

        public Map<String, Object> raw() {
            return raw;
        }
    }
}
