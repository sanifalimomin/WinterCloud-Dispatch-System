package com.wintersoft.wcds.functions;

import com.fasterxml.jackson.core.type.TypeReference;
import com.google.cloud.functions.HttpRequest;
import com.google.cloud.functions.HttpResponse;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;

import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public class AuthSecurityCheckFunction extends BaseEndpointFunction {
    public AuthSecurityCheckFunction() throws Exception {}
    @Override
    protected void handle(HttpRequest request, HttpResponse response) throws Exception {
        Map<String, Object> body = readBody(request);
        ResponseEntity<?> upstream = httpProxy.proxy(HttpMethod.POST, authApiUrl + "/auth/security_check", body, null, "Auth service", null);
        if (upstream.getStatusCode().is2xxSuccessful() && upstream.getBody() instanceof String json) {
            Map<String, Object> parsed = MAPPER.readValue(json, new TypeReference<>() {});
            if ("ok".equals(parsed.get("status"))) {
                String userId = value(parsed, "user_id");
                String role = value(parsed, "role");
                String email = value(parsed, "email");
                String sessionId = UUID.randomUUID().toString();
                long expiresAt = Instant.now().plusSeconds(86400).getEpochSecond();
                firestore.createSession(sessionId, userId, role, email == null ? "" : email, expiresAt);

                // Best-effort analytics login tracking; never block login on telemetry.
                if (analyticsApiUrl != null && !analyticsApiUrl.isBlank()) {
                    try {
                        Map<String, Object> analyticsPayload = new HashMap<>();
                        analyticsPayload.put("userId", userId);
                        analyticsPayload.put("userType", role);
                        analyticsPayload.put("email", email == null ? "" : email);
                        httpProxy.proxy(
                                HttpMethod.POST,
                                analyticsApiUrl + "/statistics/login",
                                analyticsPayload,
                                null,
                                "Analytics service",
                                Map.of("x-api-key", apiKey)
                        );
                    } catch (Exception ignored) {
                    }
                }

                ResponseCookie cookie = ResponseCookie.from("wcds_session", sessionId).httpOnly(true).secure(true).path("/").maxAge(Duration.ofDays(1)).sameSite("None").build();
                response.appendHeader(HttpHeaders.SET_COOKIE, cookie.toString());
                // Browser fallback: frontend can send x-session-id when third-party cookies are blocked.
                parsed.put("session_id", sessionId);
            }
            writeJson(response, 200, parsed);
            return;
        }
        proxyJson(response, upstream);
    }
}
