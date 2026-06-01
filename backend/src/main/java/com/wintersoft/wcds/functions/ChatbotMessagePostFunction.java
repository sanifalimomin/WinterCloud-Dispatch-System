package com.wintersoft.wcds.functions;

import com.google.cloud.functions.HttpRequest;
import com.google.cloud.functions.HttpResponse;
import org.springframework.http.HttpMethod;
import org.springframework.web.server.ResponseStatusException;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

public class ChatbotMessagePostFunction extends BaseEndpointFunction {
    public ChatbotMessagePostFunction() throws Exception {}
    @Override
    protected void handle(HttpRequest request, HttpResponse response) throws Exception {
        Map<String, Object> body = readBody(request);
        String message = value(body, "message");
        if (message == null || message.trim().isEmpty()) {
            writeJson(response, 400, Map.of("error", "message is required"));
            return;
        }

        String token = readSessionId(request);
        String dialogflowSessionId;
        boolean authenticated = false;
        String dialogflowUserType = "guest";
        String userIdForChatbot = null;

        if (token == null || token.isBlank()) {
            dialogflowSessionId = "wcds-guest";
        } else {
            Map<String, Object> session = sessions.validate(token);
            userIdForChatbot = value(session, "user_id");
            if (userIdForChatbot == null || userIdForChatbot.isBlank()) {
                throw new ResponseStatusException(org.springframework.http.HttpStatus.FORBIDDEN, "Invalid session");
            }
            dialogflowSessionId = "wcds-" + userIdForChatbot;
            authenticated = true;
            dialogflowUserType = roleToDialogflowUserType(value(session, "role"));
        }

        Map<String, Object> proxyRequest = new LinkedHashMap<>();
        proxyRequest.put("message", message.trim());
        proxyRequest.put("sessionId", dialogflowSessionId);
        proxyRequest.put("authenticated", authenticated);
        proxyRequest.put("userType", dialogflowUserType);
        if (userIdForChatbot != null && !userIdForChatbot.isBlank()) {
            proxyRequest.put("userID", userIdForChatbot);
        }

        proxyJson(response, httpProxy.proxy(
                HttpMethod.POST,
                chatbotProxyUrl,
                proxyRequest,
                null,
                "Chatbot service",
                null
        ));
    }

    private static String roleToDialogflowUserType(String role) {
        if (role == null || role.isBlank()) {
            return "guest";
        }
        return switch (role.trim().toUpperCase(Locale.ROOT)) {
            case "CLIENT" -> "client";
            case "OPERATOR" -> "operator";
            default -> "guest";
        };
    }
}
