package com.wintersoft.wcds.chatbot.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;

public class IssueTicketService {

    private static final Logger logger = LoggerFactory.getLogger(IssueTicketService.class);
    private static final ObjectMapper objectMapper = new ObjectMapper();

    private final HttpClient http = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(8))
            .build();

    private final String createUrl = firstEnv("ISSUES_CREATE_URL", "WCDS_ISSUES_CREATE_URL");
    private final String apiKey = firstEnv("APP_WCDS_API_KEY", "WCDS_API_KEY");

    public String createIssueTicket(String bookingReferenceCode, String title) {
        if (createUrl == null || createUrl.isBlank()) {
            throw new IllegalStateException("Issues create URL is not configured");
        }
        if (apiKey == null || apiKey.isBlank()) {
            throw new IllegalStateException("Issues API key is not configured");
        }
        if (bookingReferenceCode == null || bookingReferenceCode.isBlank()) {
            throw new IllegalArgumentException("booking_reference_code is required");
        }
        if (title == null || title.isBlank()) {
            throw new IllegalArgumentException("title is required");
        }

        try {
            Map<String, Object> body = new LinkedHashMap<>();
            body.put("booking_reference_code", bookingReferenceCode.trim());
            body.put("title", title.trim());

            HttpRequest request = HttpRequest.newBuilder(URI.create(createUrl))
                    .timeout(Duration.ofSeconds(12))
                    .header("Content-Type", "application/json")
                    .header("x-api-key", apiKey)
                    .POST(HttpRequest.BodyPublishers.ofString(objectMapper.writeValueAsString(body)))
                    .build();

            HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());
            int code = response.statusCode();
            String responseBody = response.body() == null ? "" : response.body();

            if (code < 200 || code >= 300) {
                throw new IllegalStateException("Issue service returned HTTP " + code + " body=" + responseBody);
            }

            @SuppressWarnings("unchecked")
            Map<String, Object> parsed = objectMapper.readValue(responseBody, Map.class);
            Object ticketId = parsed.get("issue_ticket_id");
            if (ticketId == null || String.valueOf(ticketId).isBlank()) {
                throw new IllegalStateException("Issue service response missing issue_ticket_id");
            }
            return String.valueOf(ticketId).trim();
        } catch (Exception e) {
            logger.error("Failed to create issue ticket via issue service", e);
            throw new RuntimeException("Failed to create issue ticket", e);
        }
    }

    private static String firstEnv(String... keys) {
        if (keys == null) return null;
        for (String key : keys) {
            String value = System.getenv(key);
            if (value != null && !value.isBlank()) {
                return value;
            }
        }
        return null;
    }
}
