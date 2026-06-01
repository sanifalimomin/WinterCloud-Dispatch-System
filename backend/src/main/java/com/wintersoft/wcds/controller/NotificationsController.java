package com.wintersoft.wcds.controller;

import com.wintersoft.wcds.service.NotificationService;
import com.wintersoft.wcds.service.SessionService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/notifications")
public class NotificationsController {

    private final NotificationService notifications;
    private final SessionService sessions;

    public NotificationsController(NotificationService notifications, SessionService sessions) {
        this.notifications = notifications;
        this.sessions = sessions;
    }

    // ── GET /notifications ──
    @GetMapping
    public ResponseEntity<?> getNotifications(@CookieValue(value = "wcds_session", required = false) String sessionId) {
        try {
            String userId = sessions.getUserId(sessionId);
            Map result = notifications.getNotifications(userId);
            return ResponseEntity.ok(result);
        } catch (Exception e) {
            return ResponseEntity.status(502).body(Map.of("error", e.getMessage()));
        }
    }

    // ── PATCH /notifications/{id}/read ──
    @PatchMapping("/{id}/read")
    public ResponseEntity<?> markRead(@PathVariable String id,
                                       @CookieValue(value = "wcds_session", required = false) String sessionId) {
        try {
            String userId = sessions.getUserId(sessionId);
            Map result = notifications.markRead(id, userId);
            return ResponseEntity.ok(result);
        } catch (Exception e) {
            return ResponseEntity.status(502).body(Map.of("error", e.getMessage()));
        }
    }
}
