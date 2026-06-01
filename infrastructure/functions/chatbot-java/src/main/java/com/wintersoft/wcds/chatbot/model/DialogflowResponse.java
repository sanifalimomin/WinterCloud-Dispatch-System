package com.wintersoft.wcds.chatbot.model;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.List;
import java.util.Map;

public record DialogflowResponse(
    @JsonProperty("fulfillmentResponse") FulfillmentResponse fulfillmentResponse,
    @JsonProperty("sessionInfo") SessionInfo sessionInfo
) {
    public record FulfillmentResponse(
        @JsonProperty("messages") List<ResponseMessage> messages
    ) {}

    public record ResponseMessage(
        @JsonProperty("text") TextMessage text,
        @JsonProperty("payload") Map<String, Object> payload
    ) {}

    public record TextMessage(
        @JsonProperty("text") List<String> text
    ) {}

    public record SessionInfo(
        @JsonProperty("parameters") Map<String, Object> parameters
    ) {}

    public static DialogflowResponse text(String message) {
        return new DialogflowResponse(
            new FulfillmentResponse(
                List.of(new ResponseMessage(
                    new TextMessage(List.of(message)),
                    null
                ))
            ),
            null
        );
    }

    public static DialogflowResponse error(String message) {
        return text(message);
    }
}
