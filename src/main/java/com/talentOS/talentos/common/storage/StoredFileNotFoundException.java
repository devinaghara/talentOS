package com.talentOS.talentos.common.storage;

/** The database references a file the storage no longer has: an operational problem, not a client error (500). */
public class StoredFileNotFoundException extends RuntimeException {

    public StoredFileNotFoundException(String key) {
        super("Stored file not found: " + key);
    }
}
