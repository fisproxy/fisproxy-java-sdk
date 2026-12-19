package org.fisproxy;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.fisproxy.internal.Hmac;
import org.fisproxy.internal.Json;

/**
 * Paginated response from {@code GET /api/v1/me/previous-nfa}.
 *
 * <p>Pass a reusable item's {@link PreviousNfaItem#selectionId()} into
 * {@link StartOptions.Builder#reuseNfaItemId(String)} to reuse that NFA account at zero cost.
 */
public final class PreviousNfaPage {
    private final boolean available;
    private final String playerName;
    private final List<PreviousNfaItem> items;
    private final String cursor;
    private final String nextCursor;
    private final int limit;
    private final int total;
    private final Map<String, Object> raw;

    public PreviousNfaPage(
            boolean available,
            String playerName,
            List<PreviousNfaItem> items,
            String cursor,
            String nextCursor,
            int limit,
            int total,
            Map<String, Object> raw) {
        this.available = available;
        this.playerName = playerName;
        this.items = List.copyOf(items == null ? List.of() : items);
        this.cursor = cursor;
        this.nextCursor = nextCursor;
        this.limit = limit;
        this.total = total;
        this.raw = Json.freeze(raw);
    }

    public static PreviousNfaPage fromResponse(Map<String, Object> payload) {
        List<PreviousNfaItem> items = new ArrayList<>();
        if (payload.get("items") instanceof List<?> rawItems) {
            for (Object item : rawItems) {
                items.add(PreviousNfaItem.fromMapping(item));
            }
        }
        Long limit = Hmac.asLong(payload.get("limit"));
        Long total = Hmac.asLong(payload.get("total"));
        return new PreviousNfaPage(
                Boolean.TRUE.equals(payload.get("available")),
                stringOrNull(payload.get("playerName")),
                items,
                stringOrNull(payload.get("cursor")),
                stringOrNull(payload.get("nextCursor")),
                limit == null ? items.size() : Math.toIntExact(limit),
                total == null ? items.size() : Math.toIntExact(total),
                payload);
    }

    /** Whether at least one reusable NFA account is available for the requested target. */
    public boolean available() {
        return available;
    }

    /** Player name of the most recent reusable NFA, or {@code null}. */
    public String playerName() {
        return playerName;
    }

    /** Items in the current page (includes reusable items and recently unavailable items). */
    public List<PreviousNfaItem> items() {
        return items;
    }

    public String cursor() {
        return cursor;
    }

    /** Cursor for the next page, or {@code null} if there are no more pages. */
    public String nextCursor() {
        return nextCursor;
    }

    public int limit() {
        return limit;
    }

    public int total() {
        return total;
    }

    public Map<String, Object> raw() {
        return raw;
    }

    private static String stringOrNull(Object value) {
        return value instanceof String text ? text : null;
    }

    /** A single previous-NFA entry returned by {@code GET /api/v1/me/previous-nfa}. */
    public static final class PreviousNfaItem {
        private final String status;
        private final String selectionId;
        private final String playerName;
        private final String protocol;
        private final String bannedAt;
        private final Map<String, Object> raw;

        public PreviousNfaItem(
                String status,
                String selectionId,
                String playerName,
                String protocol,
                String bannedAt,
                Map<String, Object> raw) {
            this.status = status;
            this.selectionId = selectionId;
            this.playerName = playerName;
            this.protocol = protocol;
            this.bannedAt = bannedAt;
            this.raw = Json.freeze(raw);
        }

        public static PreviousNfaItem fromMapping(Object value) {
            if (!(value instanceof Map<?, ?> map)) {
                throw new IllegalArgumentException("previous-nfa item must be an object");
            }
            Map<String, Object> data = Json.asObject(map);
            return new PreviousNfaItem(
                    data.get("status") == null ? "" : String.valueOf(data.get("status")),
                    stringOrNull(data.get("selectionId")),
                    stringOrNull(data.get("playerName")),
                    stringOrNull(data.get("protocol")),
                    stringOrNull(data.get("bannedAt")),
                    data);
        }

        /** Item status, e.g. {@code reusable}. */
        public String status() {
            return status;
        }

        /** Whether this item can be reused via {@link #selectionId()}. */
        public boolean reusable() {
            return "reusable".equals(status) && selectionId != null && !selectionId.isEmpty();
        }

        /** Opaque user-bound token to pass into {@link StartOptions.Builder#reuseNfaItemId(String)}, or {@code null}. */
        public String selectionId() {
            return selectionId;
        }

        public String playerName() {
            return playerName;
        }

        public String protocol() {
            return protocol;
        }

        /** ISO-8601 ban timestamp for unavailable items, or {@code null}. */
        public String bannedAt() {
            return bannedAt;
        }

        public Map<String, Object> raw() {
            return raw;
        }
    }
}
