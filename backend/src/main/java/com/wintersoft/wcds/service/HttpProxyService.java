package com.wintersoft.wcds.service;

import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestTemplate;

import java.util.Map;

@Service
public class HttpProxyService {

    private final RestTemplate restTemplate;

    public HttpProxyService(RestTemplate restTemplate) {
        this.restTemplate = restTemplate;
    }

    public ResponseEntity<?> proxy(HttpMethod method,
                                   String url,
                                   Object body,
                                   String sessionId,
                                   String serviceName,
                                   Map<String, String> extraHeaders) {
        if (url == null || url.isBlank()) {
            return ResponseEntity.status(503).body(Map.of("error", serviceName + " URL not configured"));
        }

        try {
            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_JSON);
            if (sessionId != null && !sessionId.isBlank()) {
                headers.set("x-session-id", sessionId);
            }
            if (extraHeaders != null) {
                extraHeaders.forEach(headers::set);
            }

            HttpEntity<?> entity = body != null ? new HttpEntity<>(body, headers) : new HttpEntity<>(headers);
            ResponseEntity<String> response = restTemplate.exchange(url, method, entity, String.class);
            return ResponseEntity.status(response.getStatusCode())
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(response.getBody());
        } catch (HttpClientErrorException e) {
            return ResponseEntity.status(e.getStatusCode()).body(e.getResponseBodyAs(Map.class));
        } catch (Exception e) {
            return ResponseEntity.status(502).body(Map.of("error", e.getMessage()));
        }
    }
}