package com.wintersoft.wcds.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.*;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

import java.util.List;
import java.util.Map;

@Service
public class NotificationService {

    private final RestTemplate restTemplate;

    @Value("${WCDS_NOTIFICATIONS_API_URL:}")
    private String notificationsApiUrl;

    @Value("${APP_WCDS_API_KEY:changeme}")
    private String apiKey;

    public NotificationService(RestTemplate restTemplate) {
        this.restTemplate = restTemplate;
    }

    public void trigger(String eventType, List<Map<String, Object>> recipients, Map<String, Object> payload) {
        if (notificationsApiUrl == null || notificationsApiUrl.isBlank()) return;
        try {
            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_JSON);
            headers.set("x-api-key", apiKey);

            Map<String, Object> body = Map.of(
                    "event_type", eventType,
                    "recipients", recipients,
                    "payload", payload
            );

            restTemplate.exchange(
                    notificationsApiUrl + "/notifications/trigger",
                    HttpMethod.POST,
                    new HttpEntity<>(body, headers),
                    Map.class
            );
        } catch (Exception e) {
            // log but never fail the caller
            System.err.println("[NotificationService] trigger failed: " + e.getMessage());
        }
    }

    public Map getNotifications(String userId) {
        HttpHeaders headers = new HttpHeaders();
        headers.set("x-api-key", apiKey);
        ResponseEntity<Map> resp = restTemplate.exchange(
                notificationsApiUrl + "/notifications?user_id=" + userId,
                HttpMethod.GET,
                new HttpEntity<>(headers),
                Map.class
        );
        return resp.getBody();
    }

    public Map markRead(String notificationId, String userId) {
        HttpHeaders headers = new HttpHeaders();
        headers.set("x-api-key", apiKey);
        ResponseEntity<Map> resp = restTemplate.exchange(
                notificationsApiUrl + "/notifications/" + notificationId + "/read?user_id=" + userId,
                HttpMethod.PATCH,
                new HttpEntity<>(headers),
                Map.class
        );
        return resp.getBody();
    }
}
