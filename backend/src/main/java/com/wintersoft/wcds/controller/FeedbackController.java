package com.wintersoft.wcds.controller;

import com.wintersoft.wcds.service.FirestoreService;
import com.wintersoft.wcds.service.NotificationService;
import com.wintersoft.wcds.service.SessionService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.util.*;

@RestController
@RequestMapping("/feedback")
public class FeedbackController {

    private final FirestoreService firestore;
    private final NotificationService notifications;
    private final SessionService sessions;

    public FeedbackController(FirestoreService firestore, NotificationService notifications, SessionService sessions) {
        this.firestore = firestore;
        this.notifications = notifications;
        this.sessions = sessions;
    }

    // ── POST /feedback ──
    @PostMapping
    public ResponseEntity<?> submitFeedback(@RequestBody Map<String, Object> body,
                                             @CookieValue(value = "wcds_session", required = false) String sessionId) {
        try {
            String clientId = sessions.getUserId(sessionId);
            String feedbackId = UUID.randomUUID().toString();

            String bookingCode = (String) body.get("booking_reference_code");
            Map<String, Object> booking = firestore.getBooking(bookingCode);

            Map<String, Object> data = new HashMap<>(body);
            data.put("feedback_id", feedbackId);
            data.put("client_id", clientId);
            data.put("created_at", Instant.now().toString());

            // Copy service/operator/worker from booking
            if (booking != null) {
                data.put("service_access_code", booking.getOrDefault("service_access_code", ""));
                data.put("operator_id", booking.getOrDefault("operator_id", ""));
                List<?> workerIds = (List<?>) booking.get("worker_ids");
                data.put("worker_id", workerIds != null && !workerIds.isEmpty() ? workerIds.get(0) : "");
            }

            // Simple sentiment analysis: based on rating
            int rating = ((Number) body.getOrDefault("rating", 3)).intValue();
            String sentiment = rating >= 4 ? "POSITIVE" : (rating <= 2 ? "NEGATIVE" : "NEUTRAL");
            data.put("sentiment", sentiment);
            data.put("sentiment_score", (rating - 1) / 4.0);

            firestore.createFeedback(data);

            // Notify operator and worker
            List<Map<String, Object>> recipients = new ArrayList<>();
            if (data.get("operator_id") != null && !"".equals(data.get("operator_id")))
                recipients.add(Map.of("user_id", data.get("operator_id")));
            if (data.get("worker_id") != null && !"".equals(data.get("worker_id")))
                recipients.add(Map.of("user_id", data.get("worker_id")));

            if (!recipients.isEmpty()) {
                notifications.trigger("FEEDBACK_RECEIVED", recipients,
                        Map.of("title", "New Feedback Received",
                                "body", "A client has submitted " + rating + "/5 star feedback.",
                                "metadata", Map.of("feedback_id", feedbackId,
                                        "booking_reference_code", bookingCode,
                                        "rating", rating,
                                        "comment", body.getOrDefault("comment", ""))));
            }

            return ResponseEntity.status(201).body(Map.of("feedback_id", feedbackId));
        } catch (Exception e) {
            return ResponseEntity.status(500).body(Map.of("error", e.getMessage()));
        }
    }

    // ── GET /feedback ──
    @GetMapping
    public ResponseEntity<?> getFeedback(
            @RequestParam(required = false) String service_access_code,
            @CookieValue(value = "wcds_session", required = false) String sessionId) {
        try {
            List<Map<String, Object>> feedbackList;
            if (service_access_code != null && !service_access_code.isBlank()) {
                feedbackList = firestore.listFeedback(service_access_code);
            } else {
                Map<String, Object> session = sessions.validate(sessionId);
                String userId = (String) session.get("user_id");
                String role = (String) session.get("role");
                if ("OPERATOR".equals(role)) {
                    feedbackList = firestore.listFeedbackByOperator(userId);
                } else {
                    feedbackList = firestore.listFeedbackByClient(userId);
                }
            }

            double avgRating = feedbackList.stream()
                    .mapToInt(f -> ((Number) f.getOrDefault("rating", 0)).intValue())
                    .average().orElse(0.0);

            long pos = feedbackList.stream().filter(f -> "POSITIVE".equals(f.get("sentiment"))).count();
            long neg = feedbackList.stream().filter(f -> "NEGATIVE".equals(f.get("sentiment"))).count();
            String overallSentiment = pos > neg ? "POSITIVE" : (neg > pos ? "NEGATIVE" : "NEUTRAL");

            return ResponseEntity.ok(Map.of(
                    "feedback", feedbackList,
                    "average_rating", Math.round(avgRating * 10.0) / 10.0,
                    "overall_sentiment", overallSentiment
            ));
        } catch (Exception e) {
            return ResponseEntity.status(500).body(Map.of("error", e.getMessage()));
        }
    }

}

