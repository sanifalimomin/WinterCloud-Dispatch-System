package com.wintersoft.wcds.model;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.time.Instant;

public record IssueTicket(
    @JsonProperty("issueTicketID") String issueTicketID,
    @JsonProperty("bookingReferenceCode") String bookingReferenceCode,
    @JsonProperty("clientID") String clientID,
    @JsonProperty("operatorID") String operatorID,
    @JsonProperty("serviceAccessCode") String serviceAccessCode,
    @JsonProperty("message") String message,
    @JsonProperty("status") IssueStatus status,
    @JsonProperty("createdAt") Instant createdAt,
    @JsonProperty("updatedAt") Instant updatedAt
) {
    public enum IssueStatus {
        PENDING,
        ASSIGNED,
        IN_PROGRESS,
        RESOLVED,
        CLOSED
    }
}
