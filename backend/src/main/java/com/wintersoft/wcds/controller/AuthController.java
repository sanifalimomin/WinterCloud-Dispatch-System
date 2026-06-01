package com.wintersoft.wcds.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.wintersoft.wcds.service.FirestoreService;
import com.wintersoft.wcds.service.HttpProxyService;
import com.wintersoft.wcds.service.SessionService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;

/**
 * Auth endpoints.
 *
 * Flow:
 *   POST /auth/register       → fn_register Lambda
 *   POST /auth/login          → fn_login Lambda (validates password, returns challenge)
 *   POST /auth/security_check → fn_security_check Lambda (validates answers),
 *                               Spring creates session in Firestore + sets HttpOnly cookie
 *   GET  /auth/me             → returns current user from session (replaces localStorage)
 *   POST /auth/logout         → deletes Firestore session + clears cookie
 *   GET  /users/{id}          → fn_get_user (proxied)
 *   PATCH /users/{id}         → fn_update_user (proxied)
 */
@RestController
@RequestMapping
public class AuthController {

    private final HttpProxyService httpProxyService;
    private final FirestoreService firestore;
    private final SessionService sessions;
    private final ObjectMapper objectMapper = new ObjectMapper();

    @Value("${WCDS_AUTH_API_URL:}")
    private String authApiUrl;

    public AuthController(HttpProxyService httpProxyService, FirestoreService firestore, SessionService sessions) {
        this.httpProxyService = httpProxyService;
        this.firestore = firestore;
        this.sessions = sessions;
    }

    // ── POST /auth/register ──
    @PostMapping("/auth/register")
    public ResponseEntity<?> register(@RequestBody Map<String, Object> body) {
        return httpProxyService.proxy(HttpMethod.POST, authApiUrl + "/auth/register", body, null, "Auth service", null);
    }

    // ── POST /auth/login ──
    @PostMapping("/auth/login")
    public ResponseEntity<?> login(@RequestBody Map<String, Object> body) {
        return httpProxyService.proxy(HttpMethod.POST, authApiUrl + "/auth/login", body, null, "Auth service", null);
    }

    // ── POST /auth/security_check ──
    // Lambda validates answers. Spring generates session, saves to Firestore, sets HttpOnly cookie.
    @PostMapping("/auth/security_check")
    public ResponseEntity<?> securityCheck(@RequestBody Map<String, Object> body,
                                           HttpServletResponse httpResponse,
                                           HttpServletRequest httpRequest) {
        ResponseEntity<?> lambdaResponse = httpProxyService.proxy(
                HttpMethod.POST, authApiUrl + "/auth/security_check", body, null, "Auth service", null);
        if (lambdaResponse.getStatusCode().is2xxSuccessful() && lambdaResponse.getBody() instanceof String json) {
            try {
                @SuppressWarnings("unchecked")
                Map<String, Object> parsed = objectMapper.readValue(json, Map.class);
                if ("ok".equals(parsed.get("status"))) {
                    String userId = (String) parsed.get("user_id");
                    String role   = (String) parsed.get("role");
                    String email  = (String) parsed.getOrDefault("email", "");
                    String sessionId = UUID.randomUUID().toString();
                    long expiresAt = Instant.now().plusSeconds(86400).getEpochSecond();

                    firestore.createSession(sessionId, userId, role, email, expiresAt);
                    boolean secureCookie = isSecureRequest(httpRequest);
                    String sameSite = secureCookie ? "None" : "Lax";

                    ResponseCookie cookie = ResponseCookie.from("wcds_session", sessionId)
                            .httpOnly(true)
                            .secure(secureCookie)
                            .path("/")
                            .maxAge(Duration.ofDays(1))
                            .sameSite(sameSite)
                            .build();
                    httpResponse.addHeader(HttpHeaders.SET_COOKIE, cookie.toString());
                    parsed.remove("session_id"); // Lambda no longer returns this, but strip just in case
                }
                return ResponseEntity.ok(parsed);
            } catch (Exception e) {
                return ResponseEntity.status(500).body(Map.of("error", "Session creation failed"));
            }
        }
        return lambdaResponse;
    }

    // ── GET /auth/me ──
    // Returns current user info from Firestore session (no localStorage needed on frontend).
    @GetMapping("/auth/me")
    public ResponseEntity<?> me(@CookieValue(value = "wcds_session", required = false) String sessionId) {
        Map<String, Object> session = sessions.validate(sessionId);
        return ResponseEntity.ok(Map.of(
                "user_id", session.get("user_id"),
                "role",    session.get("role"),
                "email",   session.getOrDefault("email", "")
        ));
    }

    // ── POST /auth/logout ──
    @PostMapping("/auth/logout")
    public ResponseEntity<?> logout(@CookieValue(value = "wcds_session", required = false) String sessionId,
                                    HttpServletResponse httpResponse,
                                    HttpServletRequest httpRequest) {
        sessions.invalidate(sessionId);
        boolean secureCookie = isSecureRequest(httpRequest);
        String sameSite = secureCookie ? "None" : "Lax";
        ResponseCookie clear = ResponseCookie.from("wcds_session", "")
                .httpOnly(true)
                .secure(secureCookie)
                .path("/")
                .maxAge(0)
                .sameSite(sameSite)
                .build();
        httpResponse.addHeader(HttpHeaders.SET_COOKIE, clear.toString());
        return ResponseEntity.ok(Map.of("status", "logged_out"));
    }

    private boolean isSecureRequest(HttpServletRequest request) {
        if (request == null) return false;
        String forwardedProto = request.getHeader("x-forwarded-proto");
        return request.isSecure() || (forwardedProto != null && forwardedProto.equalsIgnoreCase("https"));
    }

    // ── GET /users/{userId} ──
    @GetMapping("/users/{userId}")
    public ResponseEntity<?> getUser(@PathVariable String userId,
                                     @CookieValue(value = "wcds_session", required = false) String sessionId) {
        return httpProxyService.proxy(HttpMethod.GET, authApiUrl + "/users/" + userId, null, sessionId, "Auth service", null);
    }

    // ── PATCH /users/{userId} ──
    @PatchMapping("/users/{userId}")
    public ResponseEntity<?> updateUser(@PathVariable String userId,
                                        @RequestBody Map<String, Object> body,
                                        @CookieValue(value = "wcds_session", required = false) String sessionId) {
        return httpProxyService.proxy(HttpMethod.PATCH, authApiUrl + "/users/" + userId, body, sessionId, "Auth service", null);
    }
}
