package org.fisproxy;

import java.util.Map;

/** Another operation is already running (HTTP 409). */
public class ConflictException extends FisProxyException {
    private final Operation existingOperation;

    public ConflictException(int status, Map<String, ?> payload) {
        super(status, payload);
        Object existing = this.payload().get("existingOperation");
        this.existingOperation = existing instanceof Map<?, ?> ? Operation.fromMapping(existing) : null;
    }

    /** Conflicting in-flight operation returned by the server, or {@code null}. */
    public Operation existingOperation() {
        return existingOperation;
    }
}
