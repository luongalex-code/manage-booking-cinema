package com.example.project_final_cinema.repository;

import java.util.List;

public class HoldBookingError {
    private final int httpStatus;
    private final String domainCode;
    private final String userMessage;
    private final List<String> conflictSeatIds;
    private final boolean isRetryable;

    public HoldBookingError(int httpStatus, String domainCode, String userMessage,
                            List<String> conflictSeatIds, boolean isRetryable) {
        this.httpStatus = httpStatus;
        this.domainCode = domainCode;
        this.userMessage = userMessage;
        this.conflictSeatIds = conflictSeatIds;
        this.isRetryable = isRetryable;
    }

    public int getHttpStatus() { return httpStatus; }
    public String getDomainCode() { return domainCode; }
    public String getUserMessage() { return userMessage; }
    public List<String> getConflictSeatIds() { return conflictSeatIds; }
    public boolean isRetryable() { return isRetryable; }
}
