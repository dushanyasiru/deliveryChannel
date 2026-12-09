package com.dc.tracker.store;

/** A refused system change (duplicate, in use, ...); carries the HTTP status to answer with. */
public class SystemException extends RuntimeException {

    private final int status;

    public SystemException(int status, String message) {
        super(message);
        this.status = status;
    }

    public int status() {
        return status;
    }
}
