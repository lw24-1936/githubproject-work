package com.openradar.collector.github;

public class GithubHttpException extends RuntimeException {
    private final int status;
    private final long retryAfterSeconds;

    public GithubHttpException(int status, String message, long retryAfterSeconds) {
        super(message);
        this.status = status;
        this.retryAfterSeconds = retryAfterSeconds;
    }

    public int getStatus() {
        return status;
    }

    public long getRetryAfterSeconds() {
        return retryAfterSeconds;
    }
}

