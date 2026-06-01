package com.wintersoft.wcds.controller;

import com.wintersoft.wcds.service.SessionService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.client.HttpStatusCodeException;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Thin middleware: forwards {@code { message, sessionId }} to the chatbot proxy and returns the
 * proxy response body <strong>unchanged</strong> (UTF-8 JSON bytes).
 * <p>
 * Logged-in users: {@code sessionId} is {@code wcds-}{@literal <userId>} from the validated session.
 * Guests (no {@code wcds_session} cookie / {@code x-session-id}): {@code wcds-guest} so navigation
 * and public intents work without signing in.
 * <p>
 * The body is not deserialized and re-serialized (no {@code JsonNode}/ObjectMapper round-trip),
 * so Unicode in fields such as {@code response} (emoji) cannot be altered by Jackson on the way
 * back to the client.
 */
@RestController
@RequestMapping("/chatbot")
public class ChatbotController {

    private static final MediaType JSON_UTF8 =
            new MediaType("application", "json", StandardCharsets.UTF_8);

    private static final Logger log = LoggerFactory.getLogger(ChatbotController.class);

    private final RestTemplate restTemplate;
    private final SessionService sessions;

    @Value("${WCDS_CHATBOT_PROXY_URL:}")
    private String chatbotProxyUrl;

    public ChatbotController(RestTemplate restTemplate, SessionService sessions) {
        this.restTemplate = restTemplate;
        this.sessions = sessions;
    }

    @PostMapping(value = "/message", produces = "application/json;charset=UTF-8")
    public ResponseEntity<?> message(
            @RequestBody Map<String, Object> requestBody,
            @CookieValue(value = "wcds_session", required = false) String sessionCookie,
            @RequestHeader(value = "x-session-id", required = false) String sessionHeader) {

        if (chatbotProxyUrl == null || chatbotProxyUrl.isBlank()) {
            log.error("WCDS_CHATBOT_PROXY_URL is not configured");
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                    .contentType(JSON_UTF8)
                    .body("{\"error\":\"Chatbot service not configured\"}");
        }

        try {
            String token = firstNonBlank(sessionCookie, sessionHeader);
            String message = extractMessage(requestBody);
            if (message.isEmpty()) {
                return ResponseEntity.badRequest()
                        .contentType(JSON_UTF8)
                        .body("{\"error\":\"message is required\"}");
            }

            String dialogflowSessionId;
            boolean authenticated = false;
            String dialogflowUserType = "guest";
            String userIdForChatbot = null;

            if (token == null || token.isBlank()) {
                dialogflowSessionId = "wcds-guest";
            } else {
                Map<String, Object> sessionRow = sessions.validate(token);
                userIdForChatbot = stringField(sessionRow.get("user_id"));
                if (userIdForChatbot == null || userIdForChatbot.isBlank()) {
                    throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Invalid session");
                }
                dialogflowSessionId = "wcds-" + userIdForChatbot;
                authenticated = true;
                dialogflowUserType = roleToDialogflowUserType(stringField(sessionRow.get("role")));
            }

            Map<String, Object> proxyRequest = new LinkedHashMap<>();
            proxyRequest.put("message", message);
            proxyRequest.put("sessionId", dialogflowSessionId);
            proxyRequest.put("authenticated", authenticated);
            proxyRequest.put("userType", dialogflowUserType);
            if (userIdForChatbot != null && !userIdForChatbot.isBlank()) {
                proxyRequest.put("userID", userIdForChatbot);
            }

            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_JSON);

            ResponseEntity<String> upstream = restTemplate.exchange(
                    chatbotProxyUrl,
                    HttpMethod.POST,
                    new HttpEntity<>(proxyRequest, headers),
                    String.class);

            String rawBody = upstream.getBody();
            if (rawBody != null) {
                log.info("{}", rawBody);
            }

            HttpHeaders responseHeaders = withoutCorsHeaders(upstream.getHeaders());
            responseHeaders.setContentType(JSON_UTF8);
            HttpStatusCode statusCode = upstream.getStatusCode();

            if (rawBody == null || rawBody.isEmpty()) {
                return ResponseEntity.status(statusCode)
                        .headers(responseHeaders)
                        .body("{\"error\":\"Empty chatbot proxy response\"}");
            }

            return ResponseEntity.status(statusCode).headers(responseHeaders).body(rawBody);
        } catch (ResponseStatusException e) {
            throw e;
        } catch (HttpStatusCodeException e) {
            log.error("Chatbot proxy HTTP {}: {}", e.getStatusCode().value(), e.getResponseBodyAsString(), e);
            return internalServerError();
        } catch (Exception e) {
            log.error("Chatbot proxy call failed", e);
            return internalServerError();
        }
    }

    private static ResponseEntity<String> internalServerError() {
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                .contentType(JSON_UTF8)
                .body("{\"error\":\"Internal server error\"}");
    }

    private static HttpHeaders withoutCorsHeaders(HttpHeaders from) {
        HttpHeaders to = new HttpHeaders();
        from.forEach((name, values) -> {
            if (!name.toLowerCase().startsWith("access-control-")) {
                to.put(name, values);
            }
        });
        return to;
    }

    private static String extractMessage(Map<String, Object> requestBody) {
        if (requestBody == null) {
            return "";
        }
        Object m = requestBody.get("message");
        return m != null ? m.toString().trim() : "";
    }

    private static String firstNonBlank(String cookie, String header) {
        if (cookie != null && !cookie.isBlank()) {
            return cookie;
        }
        if (header != null && !header.isBlank()) {
            return header;
        }
        return null;
    }

    private static String stringField(Object value) {
        if (value == null) {
            return null;
        }
        String s = value.toString().trim();
        return s.isEmpty() ? null : s;
    }

    /**
     * Dialogflow / webhook session parameters use lowercase role buckets (see {@code NavigationHelpHandler}).
     */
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
