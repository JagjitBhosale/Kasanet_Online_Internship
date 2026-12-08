package com.onlineinternshipin.model;

import java.io.File;

public class StoredTestMedia {
    private final String storageKey;
    private final String mediaType;
    private final long byteSize;
    private final String sha256;
    private final File file;

    public StoredTestMedia(String storageKey, String mediaType, long byteSize,
                           String sha256, File file) {
        this.storageKey = storageKey;
        this.mediaType = mediaType;
        this.byteSize = byteSize;
        this.sha256 = sha256;
        this.file = file;
    }

    public String getStorageKey() {
        return storageKey;
    }

    public String getMediaType() {
        return mediaType;
    }

    public long getByteSize() {
        return byteSize;
    }

    public String getSha256() {
        return sha256;
    }

    public File getFile() {
        return file;
    }
}
