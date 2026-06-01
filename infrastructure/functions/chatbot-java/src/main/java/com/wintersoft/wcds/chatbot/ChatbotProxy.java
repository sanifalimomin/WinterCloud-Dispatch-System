package com.wintersoft.wcds.chatbot;

import com.google.cloud.dialogflow.cx.v3.*;
import com.google.api.gax.core.FixedCredentialsProvider;
import com.google.api.gax.grpc.InstantiatingGrpcChannelProvider;
import com.google.cloud.functions.HttpFunction;
import com.google.cloud.functions.HttpRequest;
import com.google.cloud.functions.HttpResponse;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.BufferedWriter;
import java.util.Map;

public class ChatbotProxy implements HttpFunction {

    private static final Logger logger = LoggerFactory.getLogger(ChatbotProxy.class);
    private static final ObjectMapper objectMapper = new ObjectMapper();

    private static final String PROJECT_ID = System.getenv("GCP_PROJECT_ID");
    private static final String LOCATION = System.getenv("DIALOGFLOW_LOCATION");
    private static final String AGENT_ID = System.getenv("DIALOGFLOW_AGENT_ID");

    @Override
    public void service(HttpRequest request, HttpResponse response) throws Exception {
        response.appendHeader("Access-Control-Allow-Origin", "*");
        response.appendHeader("Access-Control-Allow-Methods", "POST, OPTIONS");
        response.appendHeader("Access-Control-Allow-Headers", "Content-Type");
        response.appendHeader("Access-Control-Max-Age", "3600");

        if ("OPTIONS".equalsIgnoreCase(request.getMethod())) {
            response.setStatusCode(204);
            return;
        }

        response.setContentType("application/json");

        try {
            @SuppressWarnings("unchecked")
            Map<String, String> requestBody = objectMapper.readValue(
                request.getInputStream(),
                Map.class
            );

            String message = requestBody.get("message");
            String sessionId = requestBody.get("sessionId");

            if (message == null || sessionId == null) {
                response.setStatusCode(400);
                response.getWriter().write("{\"error\": \"Missing message or sessionId\"}");
                return;
            }
            String botResponse = detectIntent(message, sessionId);

            BufferedWriter writer = response.getWriter();
            writer.write(objectMapper.writeValueAsString(Map.of("response", botResponse)));

        } catch (Exception e) {
            logger.error("Error processing chatbot request", e);
            response.setStatusCode(500);
            response.getWriter().write("{\"error\": \"Internal server error\"}");
        }
    }

    private String detectIntent(String text, String sessionId) throws Exception {
        SessionsSettings sessionsSettings = SessionsSettings.newBuilder()
            .setEndpoint(String.format("%s-dialogflow.googleapis.com:443", LOCATION))
            .build();

        try (SessionsClient sessionsClient = SessionsClient.create(sessionsSettings)) {
            SessionName session = SessionName.ofProjectLocationAgentSessionName(
                PROJECT_ID, LOCATION, AGENT_ID, sessionId
            );

            TextInput.Builder textInput = TextInput.newBuilder().setText(text);
            QueryInput queryInput = QueryInput.newBuilder()
                .setText(textInput)
                .setLanguageCode("en")
                .build();

            DetectIntentRequest detectIntentRequest = DetectIntentRequest.newBuilder()
                .setSession(session.toString())
                .setQueryInput(queryInput)
                .build();

            DetectIntentResponse detectIntentResponse = sessionsClient.detectIntent(detectIntentRequest);
            QueryResult queryResult = detectIntentResponse.getQueryResult();

            if (!queryResult.getResponseMessagesList().isEmpty()) {
                ResponseMessage responseMessage = queryResult.getResponseMessages(0);
                if (responseMessage.hasText()) {
                    return responseMessage.getText().getText(0);
                }
            }

            return "I'm sorry, I didn't understand that. Could you rephrase?";
        }
    }
}
