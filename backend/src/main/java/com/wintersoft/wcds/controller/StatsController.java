package com.wintersoft.wcds.controller;

import com.wintersoft.wcds.service.FirestoreService;
import com.wintersoft.wcds.service.SessionService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.*;
import java.util.*;

@RestController
@RequestMapping("/stats")
public class StatsController {

    private final FirestoreService firestore;
    private final SessionService sessions;

    public StatsController(FirestoreService firestore, SessionService sessions) {
        this.firestore = firestore;
        this.sessions = sessions;
    }

    @GetMapping
    public ResponseEntity<?> getStats(@CookieValue(value = "wcds_session", required = false) String sessionId) {
        try {
            Map<String, Object> sessionData = sessions.validate(sessionId);
            String userId = (String) sessionData.get("user_id");
            String role = (String) sessionData.get("role");

            // ── Bookings ──
            List<Map<String, Object>> allBookings = firestore.listBookings(role, userId, null, null);
            int totalBookings = allBookings.size();
            int openBookings = 0;
            int totalCompleted = 0;
            int totalNotCompleted = 0;
            long totalMinutes = 0;
            int completedWithTime = 0;

            for (Map<String, Object> b : allBookings) {
                String status = (String) b.get("status");
                if (status == null) continue;
                switch (status) {
                    case "PENDING", "ACCEPTED", "IN_PROGRESS" -> openBookings++;
                    case "COMPLETED" -> {
                        totalCompleted++;
                        String completionTime = (String) b.get("completion_time");
                        String createdAt = (String) b.get("created_at");
                        if (completionTime != null && !completionTime.isBlank() && createdAt != null) {
                            try {
                                Instant created = Instant.parse(createdAt);
                                Instant completed = LocalDateTime.parse(completionTime)
                                        .toInstant(ZoneOffset.UTC);
                                long mins = Duration.between(created, completed).toMinutes();
                                if (mins > 0) {
                                    totalMinutes += mins;
                                    completedWithTime++;
                                }
                            } catch (Exception ignored) {}
                        }
                    }
                    case "REJECTED", "CANCELLED", "UNABLE_TO_COMPLETE" -> totalNotCompleted++;
                }
            }

            Double avgCompletionMinutes = completedWithTime > 0
                    ? Math.round((double) totalMinutes / completedWithTime * 10.0) / 10.0
                    : 60.0;

            // ── Feedback ──
            List<Map<String, Object>> feedbackList = "OPERATOR".equals(role)
                    ? firestore.listFeedbackByOperator(userId)
                    : firestore.listFeedbackByClient(userId);

            Double avgRating = null;
            String sentiment = null;
            if (!feedbackList.isEmpty()) {
                double sum = 0;
                int count = 0;
                for (Map<String, Object> f : feedbackList) {
                    Object r = f.get("rating");
                    if (r instanceof Number n) { sum += n.doubleValue(); count++; }
                }
                if (count > 0) {
                    avgRating = Math.round(sum / count * 10.0) / 10.0;
                    sentiment = avgRating >= 4 ? "POSITIVE" : avgRating <= 2 ? "NEGATIVE" : "NEUTRAL";
                }
            }

            // ── Issues ──
            int totalIssues = firestore.countIssueTickets(userId);

            Map<String, Object> stats = new HashMap<>();
            stats.put("total_bookings", totalBookings);
            stats.put("open_bookings", openBookings);
            stats.put("total_completed", totalCompleted);
            stats.put("total_not_completed", totalNotCompleted);
            stats.put("avg_completion_minutes", avgCompletionMinutes);
            stats.put("total_issues", totalIssues);
            stats.put("avg_rating", avgRating);
            stats.put("sentiment", sentiment);

            return ResponseEntity.ok(stats);
        } catch (Exception e) {
            return ResponseEntity.status(500).body(Map.of("error", e.getMessage()));
        }
    }
}
