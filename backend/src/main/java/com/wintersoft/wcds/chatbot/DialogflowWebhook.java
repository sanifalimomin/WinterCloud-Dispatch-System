package com.wintersoft.wcds.chatbot;

import com.google.cloud.functions.HttpFunction;
import com.google.cloud.functions.HttpRequest;
import com.google.cloud.functions.HttpResponse;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.wintersoft.wcds.chatbot.handler.*;
import com.wintersoft.wcds.chatbot.model.DialogflowRequest;
import com.wintersoft.wcds.chatbot.model.DialogflowResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.BufferedWriter;
import java.util.Map;

public class DialogflowWebhook implements HttpFunction {
    
    private static final Logger logger = LoggerFactory.getLogger(DialogflowWebhook.class);
    private static final ObjectMapper objectMapper = new ObjectMapper()
            .registerModule(new JavaTimeModule())
            .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);
    
    private final Map<String, IntentHandler> handlers;
    
    public DialogflowWebhook() {
        this.handlers = Map.of(
            "NavigationHelp", new NavigationHelpHandler(),
            "ServiceLookup", new ServiceLookupHandler(),
            "BookingLookup", new BookingLookupHandler(),
            "SubmitIssue", new SubmitIssueHandler()
        );
    }
    
    @Override
    public void service(HttpRequest request, HttpResponse response) throws Exception {
        response.appendHeader("Access-Control-Allow-Origin", "*");
        response.appendHeader("Access-Control-Allow-Methods", "POST, OPTIONS");
        response.appendHeader("Access-Control-Allow-Headers", "Content-Type, Authorization");
        response.appendHeader("Access-Control-Max-Age", "3600");

        if ("OPTIONS".equalsIgnoreCase(request.getMethod())) {
            response.setStatusCode(204);
            return;
        }

        response.setContentType("application/json");
        
        try {
            DialogflowRequest dialogflowRequest = objectMapper.readValue(
                request.getInputStream(),
                DialogflowRequest.class
            );
            
            String intentName = resolveIntentDisplayName(dialogflowRequest);
            String tag = dialogflowRequest.fulfillmentInfo() != null 
                ? dialogflowRequest.fulfillmentInfo().tag() 
                : "";
            
            logger.info(
                    "Received webhook request for intent: {}, tag: {}, sessionResource={}",
                    intentName,
                    tag,
                    dialogflowRequest.resolveSessionResource());
            
            DialogflowResponse dialogflowResponse = routeToHandler(intentName, tag, dialogflowRequest);
            
            BufferedWriter writer = response.getWriter();
            writer.write(objectMapper.writeValueAsString(dialogflowResponse));
            
        } catch (Exception e) {
            logger.error("Error processing webhook request", e);
            response.setStatusCode(500);
            
            DialogflowResponse errorResponse = DialogflowResponse.error(
                "Sorry, I encountered an error. Please try again."
            );
            
            BufferedWriter writer = response.getWriter();
            writer.write(objectMapper.writeValueAsString(errorResponse));
        }
    }

    private String resolveIntentDisplayName(DialogflowRequest dialogflowRequest) {
        if (dialogflowRequest.intentInfo() == null) {
            return "";
        }
        var info = dialogflowRequest.intentInfo();
        if (info.displayName() != null && !info.displayName().isBlank()) {
            return info.displayName().trim();
        }
        if (info.lastMatchedIntent() != null && !info.lastMatchedIntent().isBlank()) {
            logger.warn(
                    "Webhook missing intentInfo.displayName (cannot route by ID). lastMatchedIntent={}",
                    info.lastMatchedIntent());
        }
        return "";
    }

    private DialogflowResponse routeToHandler(String intentName, String tag, DialogflowRequest request) {
        IntentHandler handler = findHandler(intentName);
        
        if (handler == null && tag != null && !tag.isEmpty()) {
            String tagKey = tag.replace("-", "");
            StringBuilder sb = new StringBuilder();
            boolean capitalizeNext = true;
            for (char c : tagKey.toCharArray()) {
                if (c == '_' || c == '-') {
                    capitalizeNext = true;
                } else if (capitalizeNext) {
                    sb.append(Character.toUpperCase(c));
                    capitalizeNext = false;
                } else {
                    sb.append(c);
                }
            }
            handler = findHandler(sb.toString());
        }
        
        if (handler == null) {
            logger.warn("No handler found for intent: {}, tag: {}", intentName, tag);
            return DialogflowResponse.text(
                "I can help you with navigation, service lookup, booking lookup, and submitting issues."
            );
        }
        
        return handler.handle(request);
    }

    private IntentHandler findHandler(String key) {
        if (key == null || key.isBlank()) {
            return null;
        }
        IntentHandler direct = handlers.get(key);
        if (direct != null) {
            return direct;
        }
        String trimmed = key.trim();
        for (Map.Entry<String, IntentHandler> e : handlers.entrySet()) {
            if (e.getKey().equalsIgnoreCase(trimmed)) {
                return e.getValue();
            }
        }
        return null;
    }
}
