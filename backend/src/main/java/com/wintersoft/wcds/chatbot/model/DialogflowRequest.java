package com.wintersoft.wcds.chatbot.model;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.Map;

@JsonIgnoreProperties(ignoreUnknown = true)
public record DialogflowRequest(
    @JsonProperty("detectIntentResponseId") String detectIntentResponseId,
    @JsonProperty("intentInfo") IntentInfo intentInfo,
    @JsonProperty("pageInfo") PageInfo pageInfo,
    @JsonProperty("sessionInfo") SessionInfo sessionInfo,
    @JsonProperty("fulfillmentInfo") FulfillmentInfo fulfillmentInfo,
    @JsonProperty("messages") java.util.List<Message> messages,
    @JsonProperty("text") String text,
    @JsonProperty("languageCode") String languageCode,
    @JsonProperty("session") String session
) {
    public String resolveSessionResource() {
        if (session != null && !session.isBlank()) {
            return session;
        }
        if (sessionInfo != null && sessionInfo.session() != null && !sessionInfo.session().isBlank()) {
            return sessionInfo.session();
        }
        return null;
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record IntentInfo(
        @JsonProperty("lastMatchedIntent") String lastMatchedIntent,
        @JsonProperty("displayName") String displayName,
        @JsonProperty("confidence") Double confidence,
        @JsonProperty("parameters") Map<String, ParameterValue> parameters
    ) {}
    
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record ParameterValue(
        @JsonProperty("originalValue") String originalValue,
        @JsonProperty("resolvedValue") Object resolvedValue
    ) {}
    
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record PageInfo(
        @JsonProperty("currentPage") String currentPage,
        @JsonProperty("displayName") String displayName
    ) {}
    
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record SessionInfo(
        @JsonProperty("session") String session,
        @JsonProperty("parameters") Map<String, Object> parameters
    ) {}
    
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record FulfillmentInfo(
        @JsonProperty("tag") String tag
    ) {}
    
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Message(
        @JsonProperty("text") TextMessage text,
        @JsonProperty("payload") Map<String, Object> payload
    ) {}
    
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record TextMessage(
        @JsonProperty("text") java.util.List<String> text
    ) {}
}
