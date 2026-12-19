package org.fisproxy;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.fisproxy.internal.Hmac;
import org.fisproxy.internal.Json;

/** A service entry returned by {@code GET /api/v1/me/services}. */
public final class ServiceInfo {
    private final String id;
    private final String name;
    private final String alias;
    private final String description;
    private final int displayOrder;
    private final String type;
    private final String target;
    private final String targetMode;
    private final List<ServiceTarget> targets;
    private final List<String> targetBlacklist;
    private final String rate;
    private final boolean enabled;
    private final boolean allowAutoNfa;
    private final int entranceCount;
    private final boolean hasAccess;
    private final String accessReason;
    private final boolean subscriptionActive;
    private final Map<String, Object> raw;

    public ServiceInfo(
            String id,
            String name,
            String alias,
            String description,
            int displayOrder,
            String type,
            String target,
            String targetMode,
            List<ServiceTarget> targets,
            List<String> targetBlacklist,
            String rate,
            boolean enabled,
            boolean allowAutoNfa,
            int entranceCount,
            boolean hasAccess,
            String accessReason,
            boolean subscriptionActive,
            Map<String, Object> raw) {
        this.id = id;
        this.name = name;
        this.alias = alias;
        this.description = description;
        this.displayOrder = displayOrder;
        this.type = type;
        this.target = target;
        this.targetMode = targetMode;
        this.targets = List.copyOf(targets == null ? List.of() : targets);
        this.targetBlacklist = List.copyOf(targetBlacklist == null ? List.of() : targetBlacklist);
        this.rate = rate;
        this.enabled = enabled;
        this.allowAutoNfa = allowAutoNfa;
        this.entranceCount = entranceCount;
        this.hasAccess = hasAccess;
        this.accessReason = accessReason;
        this.subscriptionActive = subscriptionActive;
        this.raw = Json.freeze(raw);
    }

    public static ServiceInfo fromMapping(Object value) {
        if (!(value instanceof Map<?, ?> map)) {
            throw new IllegalArgumentException("service must be an object");
        }
        Map<String, Object> data = Json.asObject(map);
        List<ServiceTarget> targets = new ArrayList<>();
        if (data.get("targets") instanceof List<?> rawTargets) {
            for (Object item : rawTargets) {
                if (item instanceof Map<?, ?>) {
                    targets.add(ServiceTarget.fromMapping(item));
                }
            }
        }
        List<String> blacklist = new ArrayList<>();
        if (data.get("targetBlacklist") instanceof List<?> rawBlacklist) {
            for (Object item : rawBlacklist) {
                if (item instanceof String text) {
                    blacklist.add(text);
                }
            }
        }
        Long order = Hmac.asLong(data.get("displayOrder"));
        Long entranceCount = Hmac.asLong(data.get("entranceCount"));
        Object rateValue = data.get("rate");
        String id = stringify(data.get("id"));
        String name = stringOrNull(data.get("name"));
        return new ServiceInfo(
                id,
                name == null || name.isEmpty() ? id : name,
                stringOrNull(data.get("alias")),
                stringOrNull(data.get("description")),
                order == null ? 0 : Math.toIntExact(order),
                stringOrNull(data.get("type")),
                stringOrNull(data.get("target")),
                stringOrNull(data.get("targetMode")),
                targets,
                blacklist,
                rateValue == null ? null : DecimalStrings.decimalStr(rateValue),
                !Boolean.FALSE.equals(data.get("enabled")),
                !Boolean.FALSE.equals(data.get("allowAutoNfa")),
                entranceCount == null ? 0 : Math.toIntExact(entranceCount),
                Boolean.TRUE.equals(data.get("hasAccess")),
                stringOrNull(data.get("accessReason")),
                Boolean.TRUE.equals(data.get("subscriptionActive")),
                data);
    }

    /** Service ID to pass into {@link StartOptions.Builder#serviceId(String)} or {@link Client#entrances(String)}. */
    public String id() {
        return id;
    }

    /** Display name. */
    public String name() {
        return name;
    }

    public String alias() {
        return alias;
    }

    public String description() {
        return description;
    }

    public int displayOrder() {
        return displayOrder;
    }

    public String type() {
        return type;
    }

    /** Default upstream target address, if any. */
    public String target() {
        return target;
    }

    /** Target selection mode (e.g. fixed, preset, custom). */
    public String targetMode() {
        return targetMode;
    }

    /** Allowed preset targets configured on this service. */
    public List<ServiceTarget> targets() {
        return targets;
    }

    /** Blacklisted target hostnames/patterns for this service. */
    public List<String> targetBlacklist() {
        return targetBlacklist;
    }

    /** Billing rate as a decimal string (do not convert to floating point), or {@code null}. */
    public String rate() {
        return rate;
    }

    public boolean enabled() {
        return enabled;
    }

    /** Whether AutoNFA is permitted on this service. */
    public boolean allowAutoNfa() {
        return allowAutoNfa;
    }

    /** Number of visible connection entrances for this service. */
    public int entranceCount() {
        return entranceCount;
    }

    /** Whether the current user has sufficient entitlement to start this service. */
    public boolean hasAccess() {
        return hasAccess;
    }

    /** Denial reason when {@link #hasAccess()} is {@code false}, or {@code null}. */
    public String accessReason() {
        return accessReason;
    }

    public boolean subscriptionActive() {
        return subscriptionActive;
    }

    /** Full raw JSON object for forward compatibility with new fields. */
    public Map<String, Object> raw() {
        return raw;
    }

    private static String stringify(Object value) {
        return value == null ? "" : String.valueOf(value);
    }

    private static String stringOrNull(Object value) {
        return value instanceof String text ? text : null;
    }

    /** A preset upstream target listed under {@link ServiceInfo#targets()}. */
    public static final class ServiceTarget {
        private final String id;
        private final String name;
        private final String endpoint;
        private final Map<String, Object> raw;

        public ServiceTarget(String id, String name, String endpoint, Map<String, Object> raw) {
            this.id = id;
            this.name = name;
            this.endpoint = endpoint;
            this.raw = Json.freeze(raw);
        }

        public static ServiceTarget fromMapping(Object value) {
            if (!(value instanceof Map<?, ?> map)) {
                throw new IllegalArgumentException("service target must be an object");
            }
            Map<String, Object> data = Json.asObject(map);
            return new ServiceTarget(
                    stringOrNull(data.get("id")),
                    stringOrNull(data.get("name")),
                    stringOrNull(data.get("endpoint")),
                    data);
        }

        public String id() {
            return id;
        }

        public String name() {
            return name;
        }

        /** Target address to pass into {@link StartOptions.Builder#target(String)}. */
        public String endpoint() {
            return endpoint;
        }

        public Map<String, Object> raw() {
            return raw;
        }
    }
}
