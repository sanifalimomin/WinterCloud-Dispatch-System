package com.wintersoft.wcds.model;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.time.Instant;

public record Message(
    @JsonProperty("messageID") String messageID,
    @JsonProperty("issueTicketID") String issueTicketID,
    @JsonProperty("senderID") String senderID,
    @JsonProperty("senderType") String senderType,
    @JsonProperty("content") String content,
    @JsonProperty("timestamp") Instant timestamp
) {}
