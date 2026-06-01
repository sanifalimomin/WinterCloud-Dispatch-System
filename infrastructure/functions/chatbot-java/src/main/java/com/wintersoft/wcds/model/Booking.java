package com.wintersoft.wcds.model;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;

public record Booking(
    @JsonProperty("bookingReferenceCode") String bookingReferenceCode,
    @JsonProperty("clientID") String clientID,
    @JsonProperty("serviceAccessCode") String serviceAccessCode,
    @JsonProperty("date") LocalDate date,
    @JsonProperty("time") LocalTime time,
    @JsonProperty("status") BookingStatus status,
    @JsonProperty("operatorID") String operatorID,
    @JsonProperty("createdAt") Instant createdAt,
    @JsonProperty("updatedAt") Instant updatedAt
) {
    public enum BookingStatus {
        PENDING,
        ACCEPTED,
        REJECTED,
        IN_PROGRESS,
        COMPLETED
    }
}
