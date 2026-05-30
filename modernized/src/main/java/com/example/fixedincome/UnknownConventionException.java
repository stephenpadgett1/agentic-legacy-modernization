package com.example.fixedincome;

/**
 * Thrown when a convention code cannot be resolved. The legacy code silently
 * fell back to a (subtly buggy) default 30/360 branch on an unknown convention;
 * the modernized engine fails fast instead.
 */
public class UnknownConventionException extends IllegalArgumentException {

    private static final long serialVersionUID = 1L;

    public UnknownConventionException(String message) {
        super(message);
    }
}
