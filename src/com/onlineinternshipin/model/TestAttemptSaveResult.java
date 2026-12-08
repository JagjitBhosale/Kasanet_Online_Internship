package com.onlineinternshipin.model;

public class TestAttemptSaveResult {
    private boolean timedOut;
    private int attemptedCount;
    private int notAttemptedCount;
    private int reviewCount;
    private long remainingSeconds;

    public boolean isTimedOut() {
        return timedOut;
    }

    public void setTimedOut(boolean timedOut) {
        this.timedOut = timedOut;
    }

    public int getAttemptedCount() {
        return attemptedCount;
    }

    public void setAttemptedCount(int attemptedCount) {
        this.attemptedCount = attemptedCount;
    }

    public int getNotAttemptedCount() {
        return notAttemptedCount;
    }

    public void setNotAttemptedCount(int notAttemptedCount) {
        this.notAttemptedCount = notAttemptedCount;
    }

    public int getReviewCount() {
        return reviewCount;
    }

    public void setReviewCount(int reviewCount) {
        this.reviewCount = reviewCount;
    }

    public long getRemainingSeconds() {
        return remainingSeconds;
    }

    public void setRemainingSeconds(long remainingSeconds) {
        this.remainingSeconds = remainingSeconds;
    }
}
