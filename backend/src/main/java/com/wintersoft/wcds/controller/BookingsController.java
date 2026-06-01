package com.wintersoft.wcds.controller;

import com.wintersoft.wcds.service.FirestoreService;
import com.wintersoft.wcds.service.NotificationService;
import com.wintersoft.wcds.service.SessionService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.util.*;

@RestController
@RequestMapping("/bookings")
public class BookingsController {

    private final FirestoreService firestore;
    private final NotificationService notifications;
    private final SessionService sessions;

    public BookingsController(FirestoreService firestore, NotificationService notifications, SessionService sessions) {
        this.firestore = firestore;
        this.notifications = notifications;
        this.sessions = sessions;
    }

    // ── POST /bookings ──
    @PostMapping
    public ResponseEntity<?> createBooking(@RequestBody Map<String, Object> body,
                                            @CookieValue(value = "wcds_session", required = false) String sessionId) {
        try {
            String clientId = sessions.getUserId(sessionId);
            String refCode = "BK-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();

            // Look up operator from the service
            String serviceCode = (String) body.get("service_access_code");
            String operatorId = null;
            if (serviceCode != null) {
                Map<String, Object> service = firestore.getService(serviceCode);
                if (service != null) {
                    @SuppressWarnings("unchecked")
                    List<String> ownerIds = (List<String>) service.get("owner_ids");
                    if (ownerIds != null && !ownerIds.isEmpty()) operatorId = ownerIds.get(0);
                }
            }

            Map<String, Object> data = new HashMap<>(body);
            data.put("booking_reference_code", refCode);
            data.put("client_id", clientId);
            data.put("operator_id", operatorId);
            data.put("status", "PENDING");
            data.put("created_at", Instant.now().toString());
            data.put("updated_at", Instant.now().toString());

            // Apply discount if provided
            String discountCode = (String) body.get("discount_code");
            if (discountCode != null && !discountCode.isBlank()) {
                Map<String, Object> dc = firestore.getDiscountCode(discountCode);
                if (dc != null) {
                    data.put("discount_percent", dc.get("discount_percent"));
                    firestore.incrementDiscountUse(discountCode);
                }
            }

            firestore.createBooking(data);

            notifications.trigger("BOOKING_CREATED",
                    List.of(Map.of("user_id", clientId)),
                    Map.of("title", "Booking Created",
                            "body", "Your booking " + refCode + " for service " + serviceCode + " has been submitted.",
                            "metadata", Map.of("booking_reference_code", refCode)));

            if (operatorId != null) {
                notifications.trigger("BOOKING_CREATED",
                        List.of(Map.of("user_id", operatorId)),
                        Map.of("title", "New Booking Received",
                                "body", "A new booking " + refCode + " for service " + serviceCode + " has been created.",
                                "metadata", Map.of("booking_reference_code", refCode)));
            }

            return ResponseEntity.status(201).body(Map.of(
                    "booking_reference_code", refCode,
                    "status", "PENDING"
            ));
        } catch (Exception e) {
            return ResponseEntity.status(500).body(Map.of("error", e.getMessage()));
        }
    }

    // ── GET /bookings ──
    @GetMapping
    public ResponseEntity<?> listBookings(@CookieValue(value = "wcds_session", required = false) String sessionId,
                                           @RequestParam(required = false) String status,
                                           @RequestParam(required = false) String date) {
        try {
            Map<String, Object> sessionData = sessions.validate(sessionId);
            String userId = (String) sessionData.get("user_id");
            String userRole = (String) sessionData.get("role");
            List<Map<String, Object>> bookings = firestore.listBookings(userRole, userId, status, date);
            return ResponseEntity.ok(Map.of("bookings", bookings));
        } catch (Exception e) {
            return ResponseEntity.status(500).body(Map.of("error", e.getMessage()));
        }
    }

    // ── GET /bookings/{code} ──
    @GetMapping("/{code}")
    public ResponseEntity<?> getBooking(@PathVariable String code,
                                         @CookieValue(value = "wcds_session", required = false) String sessionId) {
        try {
            Map<String, Object> booking = firestore.getBooking(code);
            if (booking == null) return ResponseEntity.status(404).body(Map.of("error", "Booking not found"));
            return ResponseEntity.ok(booking);
        } catch (Exception e) {
            return ResponseEntity.status(500).body(Map.of("error", e.getMessage()));
        }
    }

    // ── PATCH /bookings/{code}/accept ──
    @PatchMapping("/{code}/accept")
    public ResponseEntity<?> acceptBooking(@PathVariable String code,
                                            @RequestBody(required = false) Map<String, Object> body,
                                            @CookieValue(value = "wcds_session", required = false) String sessionId) {
        try {
            Map<String, Object> booking = firestore.getBooking(code);
            if (booking == null) return ResponseEntity.status(404).body(Map.of("error", "Booking not found"));
            if (!"PENDING".equals(booking.get("status")))
                return ResponseEntity.status(400).body(Map.of("error", "Booking is not PENDING"));

            String notes = body != null ? (String) body.get("notes") : null;
            Map<String, Object> updates = new HashMap<>();
            updates.put("status", "ACCEPTED");
            if (notes != null && !notes.isBlank()) updates.put("accept_or_reject_reason", notes);
            firestore.updateBooking(code, updates);

            if (notes != null && !notes.isBlank()) {
                firestore.appendStatusNote(code, Map.of(
                        "from_state", booking.get("status"),
                        "to_state", "ACCEPTED",
                        "note_time", Instant.now().toString(),
                        "note_text", notes));
            }

            String clientId = (String) booking.get("client_id");
            String operatorId = sessions.getUserId(sessionId);
            Map<String, Object> meta = new HashMap<>();
            meta.put("booking_reference_code", code);
            if (notes != null && !notes.isBlank()) meta.put("additional_notes", notes);
            notifications.trigger("BOOKING_ACCEPTED",
                    List.of(Map.of("user_id", clientId), Map.of("user_id", operatorId)),
                    Map.of("title", "Booking Accepted",
                            "body", "Your booking " + code + " has been accepted.",
                            "metadata", meta));

            return ResponseEntity.ok(Map.of("status", "ACCEPTED"));
        } catch (Exception e) {
            return ResponseEntity.status(500).body(Map.of("error", e.getMessage()));
        }
    }

    // ── PATCH /bookings/{code}/reject ──
    @PatchMapping("/{code}/reject")
    public ResponseEntity<?> rejectBooking(@PathVariable String code,
                                            @RequestBody(required = false) Map<String, Object> body,
                                            @CookieValue(value = "wcds_session", required = false) String sessionId) {
        try {
            Map<String, Object> booking = firestore.getBooking(code);
            if (booking == null) return ResponseEntity.status(404).body(Map.of("error", "Booking not found"));

            String notes = body != null ? (String) body.get("notes") : null;
            Map<String, Object> updates = new HashMap<>();
            updates.put("status", "REJECTED");
            if (notes != null && !notes.isBlank()) updates.put("accept_or_reject_reason", notes);
            firestore.updateBooking(code, updates);

            if (notes != null && !notes.isBlank()) {
                firestore.appendStatusNote(code, Map.of(
                        "from_state", booking.get("status"),
                        "to_state", "REJECTED",
                        "note_time", Instant.now().toString(),
                        "note_text", notes));
            }

            String clientId = (String) booking.get("client_id");
            String operatorId = sessions.getUserId(sessionId);
            Map<String, Object> meta = new HashMap<>();
            meta.put("booking_reference_code", code);
            if (notes != null && !notes.isBlank()) meta.put("additional_notes", notes);
            notifications.trigger("BOOKING_REJECTED",
                    List.of(Map.of("user_id", clientId), Map.of("user_id", operatorId)),
                    Map.of("title", "Booking Rejected",
                            "body", "Your booking " + code + " has been rejected.",
                            "metadata", meta));

            return ResponseEntity.ok(Map.of("status", "REJECTED"));
        } catch (Exception e) {
            return ResponseEntity.status(500).body(Map.of("error", e.getMessage()));
        }
    }

    // ── PATCH /bookings/{code}/status ──
    @PatchMapping("/{code}/status")
    public ResponseEntity<?> updateStatus(@PathVariable String code,
                                           @RequestBody Map<String, Object> body,
                                           @CookieValue(value = "wcds_session", required = false) String sessionId) {
        try {
            Map<String, Object> booking = firestore.getBooking(code);
            if (booking == null) return ResponseEntity.status(404).body(Map.of("error", "Booking not found"));

            String fromState = (String) booking.get("status");
            String newStatus = (String) body.get("status");
            String notes = (String) body.get("notes");
            String completionTime = (String) body.get("completion_time");

            Map<String, Object> updates = new HashMap<>();
            updates.put("status", newStatus);
            if (notes != null && !notes.isBlank()) updates.put("completion_notes", notes);
            if (completionTime != null && !completionTime.isBlank()) updates.put("completion_time", completionTime);
            firestore.updateBooking(code, updates);

            if (notes != null && !notes.isBlank()) {
                firestore.appendStatusNote(code, Map.of(
                        "from_state", fromState,
                        "to_state", newStatus,
                        "note_time", Instant.now().toString(),
                        "note_text", notes));
            }

            String clientId = (String) booking.get("client_id");
            String operatorId = (String) booking.get("operator_id");
            List<Map<String, Object>> recipients = new ArrayList<>();
            recipients.add(Map.of("user_id", clientId));
            if (operatorId != null) recipients.add(Map.of("user_id", operatorId));

            Map<String, Object> meta = new HashMap<>();
            meta.put("booking_reference_code", code);
            meta.put("status", newStatus);
            if (completionTime != null && !completionTime.isBlank()) meta.put("completion_time", completionTime);
            if (notes != null && !notes.isBlank()) meta.put("note_text", notes);
            notifications.trigger(newStatus, recipients,
                    Map.of("title", "Booking Status Update",
                            "body", "Booking " + code + " is now " + newStatus,
                            "metadata", meta));

            return ResponseEntity.ok(Map.of("status", newStatus, "updated_at", Instant.now().toString()));
        } catch (Exception e) {
            return ResponseEntity.status(500).body(Map.of("error", e.getMessage()));
        }
    }

    // ── DELETE /bookings/{code} ──
    @DeleteMapping("/{code}")
    public ResponseEntity<?> cancelBooking(@PathVariable String code,
                                            @CookieValue(value = "wcds_session", required = false) String sessionId) {
        try {
            Map<String, Object> booking = firestore.getBooking(code);
            if (booking == null) return ResponseEntity.status(404).body(Map.of("error", "Booking not found"));

            cancelAndNotify(code, booking);
            return ResponseEntity.ok(Map.of("deleted", true));
        } catch (Exception e) {
            return ResponseEntity.status(500).body(Map.of("error", e.getMessage()));
        }
    }

    /** Shared cancellation logic — used by the DELETE endpoint and by service deletion cascade. */
    public void cancelAndNotify(String code, Map<String, Object> booking) throws Exception {
        firestore.deleteBooking(code);

        String clientId = (String) booking.get("client_id");
        String operatorId = (String) booking.get("operator_id");

        List<Map<String, Object>> recipients = new ArrayList<>();
        if (clientId != null) recipients.add(Map.of("user_id", clientId));
        if (operatorId != null) recipients.add(Map.of("user_id", operatorId));

        if (!recipients.isEmpty()) {
            notifications.trigger("BOOKING_CANCELLED", recipients,
                    Map.of("title", "Booking Cancelled",
                            "body", "Booking " + code + " has been cancelled.",
                            "metadata", Map.of("booking_reference_code", code)));
        }
    }
}
