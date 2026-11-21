package com.weshape.backend.exception;

import java.util.Map;

/**
 * Rule violations that validation annotations cannot express — anything needing
 * more than one field, or a database lookup.
 */
public class ValidationException extends RuntimeException {

    private final transient Map<String, String> fieldErrors;

    public ValidationException(String field, String message) {
        super(message);
        this.fieldErrors = Map.of(field, message);
    }

    /** Several faults at once: field → why. */
    public ValidationException(String message, Map<String, String> fieldErrors) {
        super(message);
        this.fieldErrors = java.util.Collections.unmodifiableMap(new java.util.LinkedHashMap<>(fieldErrors));
    }

    public Map<String, String> getFieldErrors() {
        return fieldErrors;
    }
}
