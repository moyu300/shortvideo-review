package com.high.video.entity;

public final class VideoStatus {

    public static final String UPLOADING = "UPLOADING";
    public static final String UPLOADED = "UPLOADED";
    public static final String TRANSCODING = "TRANSCODING";
    public static final String REVIEWING = "REVIEWING";
    public static final String PENDING_REVIEW = "PENDING_REVIEW";
    public static final String PUBLISHED = "PUBLISHED";
    public static final String REJECTED = "REJECTED";
    public static final String TAKEN_DOWN = "TAKEN_DOWN";
    public static final String FAILED = "FAILED";

    private VideoStatus() {
    }
}
