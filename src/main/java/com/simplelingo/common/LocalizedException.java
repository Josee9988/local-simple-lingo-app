package com.simplelingo.common;

/**
 * An error the learner should read, in their own language. Carries a message <em>key</em> (see
 * {@code static/i18n/*.json}) and its arguments; the web layer turns it into text and an HTTP status.
 */
public class LocalizedException extends RuntimeException {

    private final String key;
    private final transient Object[] args;
    private final int status;

    public LocalizedException(String key, Object... args) {
        this(400, key, args);
    }

    public LocalizedException(int status, String key, Object... args) {
        super(key);
        this.key = key;
        this.args = args;
        this.status = status;
    }

    public String key() {
        return key;
    }

    public Object[] args() {
        return args;
    }

    public int status() {
        return status;
    }
}
