package com.onlineinternshipin.model;

public class TestMediaAsset {
    private long mediaAssetId;
    private String mediaType;
    private String storageKey;
    private int displayOrder;

    public long getMediaAssetId() {
        return mediaAssetId;
    }

    public void setMediaAssetId(long mediaAssetId) {
        this.mediaAssetId = mediaAssetId;
    }

    public String getMediaType() {
        return mediaType;
    }

    public void setMediaType(String mediaType) {
        this.mediaType = mediaType;
    }

    public String getStorageKey() {
        return storageKey;
    }

    public void setStorageKey(String storageKey) {
        this.storageKey = storageKey;
    }

    public int getDisplayOrder() {
        return displayOrder;
    }

    public void setDisplayOrder(int displayOrder) {
        this.displayOrder = displayOrder;
    }
}
