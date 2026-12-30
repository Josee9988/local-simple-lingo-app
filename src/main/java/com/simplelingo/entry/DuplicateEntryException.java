package com.simplelingo.entry;

public class DuplicateEntryException extends RuntimeException {

    private final String key;
    private final transient Object[] args;

    public DuplicateEntryException(String front, String back) {
        super("Duplicate entry \"" + front + "\" = \"" + back + "\"");
        this.key = "error.duplicate";
        this.args = new Object[] {front, back};
    }

    private DuplicateEntryException() {
        super("Duplicate image");
        this.key = "error.duplicateImage";
        this.args = new Object[0];
    }

    public static DuplicateEntryException image() {
        return new DuplicateEntryException();
    }

    public String key() {
        return key;
    }

    public Object[] args() {
        return args;
    }
}
