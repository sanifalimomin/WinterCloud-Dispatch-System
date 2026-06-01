package com.wintersoft.wcds.chatbot.model;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.LinkedHashMap;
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
        return success("Generic", message, Map.of());
    }

    public static DialogflowResponse success(String intent, String message, Map<String, Object> data) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("status", "ok");
        payload.put("intent", intent);
        payload.put("response", message);
        payload.put("data", data != null ? data : Map.of());

        return new DialogflowResponse(
            new FulfillmentResponse(
                List.of(new ResponseMessage(
                    new TextMessage(List.of(message)),
                    payload
                ))
            ),
            null
        );
    }
    
    public static DialogflowResponse error(String message) {
        return error("Generic", message, Map.of());
    }

    public static DialogflowResponse error(String intent, String message, Map<String, Object> data) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("status", "error");
        payload.put("intent", intent);
        payload.put("response", message);
        payload.put("error", message);
        payload.put("data", data != null ? data : Map.of());
        return new DialogflowResponse(
            new FulfillmentResponse(
                List.of(new ResponseMessage(
                    new TextMessage(List.of(message)),
                    payload
                ))
            ),
            null
        );
    }
}
