package com.simplelingo.entry;

public class EntryNotFoundException extends RuntimeException {

    private final long id;

    public EntryNotFoundException(long id) {
        super("No such entry: " + id);
        this.id = id;
    }

    public long id() {
        return id;
    }
}
