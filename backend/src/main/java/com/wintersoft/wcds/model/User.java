package com.wintersoft.wcds.model;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.time.Instant;

public record User(
    @JsonProperty("userID") String userID,
    @JsonProperty("email") String email,
    @JsonProperty("userType") UserType userType,
    @JsonProperty("securityQuestion") String securityQuestion,
    @JsonProperty("securityAnswerHash") String securityAnswerHash,
    @JsonProperty("caesarKey") Integer caesarKey,
    @JsonProperty("createdAt") Instant createdAt,
    @JsonProperty("updatedAt") Instant updatedAt
) {
    public enum UserType {
        GUEST,
        CLIENT,
        OPERATOR
    }
}
