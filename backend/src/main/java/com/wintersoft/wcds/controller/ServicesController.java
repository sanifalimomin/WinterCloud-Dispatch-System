package com.wintersoft.wcds.controller;

import com.wintersoft.wcds.service.FirestoreService;
import com.wintersoft.wcds.service.NotificationService;
import com.wintersoft.wcds.service.SessionService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.util.*;

@RestController
@RequestMapping("/services")
public class ServicesController {

    private final FirestoreService firestore;
    private final NotificationService notifications;
    private final SessionService sessions;

    public ServicesController(FirestoreService firestore, NotificationService notifications, SessionService sessions) {
        this.firestore = firestore;
        this.notifications = notifications;
        this.sessions = sessions;
    }

    // ── GET /services ──
    @GetMapping
    public ResponseEntity<?> listServices(@RequestParam(required = false) String status) {
        try {
            List<Map<String, Object>> services = firestore.listServices(status);
            return ResponseEntity.ok(Map.of("services", services));
        } catch (Exception e) {
            return ResponseEntity.status(500).body(Map.of("error", e.getMessage()));
        }
    }

    // ── GET /services/{code} ──
    @GetMapping("/{code}")
    public ResponseEntity<?> getService(@PathVariable String code) {
        try {
            Map<String, Object> service = firestore.getService(code);
            if (service == null) return ResponseEntity.status(404).body(Map.of("error", "Service not found"));
            return ResponseEntity.ok(service);
        } catch (Exception e) {
            return ResponseEntity.status(500).body(Map.of("error", e.getMessage()));
        }
    }

    // ── POST /services ──
    @PostMapping
    public ResponseEntity<?> createService(@RequestBody Map<String, Object> body,
                                            @CookieValue(value = "wcds_session", required = false) String sessionId) {
        try {
            String code = "SVC-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
            String operatorId = sessions.getUserId(sessionId);

            Map<String, Object> data = new HashMap<>(body);
            data.put("service_access_code", code);
            data.put("status", "active");
            data.put("owner_ids", List.of(operatorId));
            data.put("created_at", Instant.now().toString());
            data.put("updated_at", Instant.now().toString());

            firestore.createService(data);

            notifications.trigger("SERVICE_CREATED",
                    List.of(Map.of("user_id", operatorId)),
                    Map.of("title", "Service Created",
                            "body", "Your service has been created with code " + code + ".",
                            "metadata", Map.of("service_access_code", code)));

            return ResponseEntity.status(201).body(Map.of("service_access_code", code));
        } catch (Exception e) {
            return ResponseEntity.status(500).body(Map.of("error", e.getMessage()));
        }
    }

    // ── PATCH /services/{code} ──
    @PatchMapping("/{code}")
    public ResponseEntity<?> updateService(@PathVariable String code,
                                            @RequestBody Map<String, Object> body,
                                            @CookieValue(value = "wcds_session", required = false) String sessionId) {
        try {
            Map<String, Object> existing = firestore.getService(code);
            if (existing == null) return ResponseEntity.status(404).body(Map.of("error", "Service not found"));

            Map<String, Object> updates = new HashMap<>(body);
            updates.remove("update_existing_booking_prices");
            updates.put("updated_at", Instant.now().toString());
            firestore.updateService(code, updates);

            // Notify affected clients if price changed
            if (body.containsKey("hourly_rate")) {
                notifications.trigger("SERVICE_MODIFIED",
                        List.of(Map.of("user_id", sessions.getUserId(sessionId))),
                        Map.of("title", "Service Updated", "body", "A service you've booked has been modified.",
                                "metadata", Map.of("service_access_code", code)));
            }
            return ResponseEntity.ok(Map.of("status", "updated", "affected_bookings", 0));
        } catch (Exception e) {
            return ResponseEntity.status(500).body(Map.of("error", e.getMessage()));
        }
    }

    // ── DELETE /services/{code} ──
    @DeleteMapping("/{code}")
    public ResponseEntity<?> deleteService(@PathVariable String code,
                                            @CookieValue(value = "wcds_session", required = false) String sessionId) {
        try {
            Map<String, Object> existing = firestore.getService(code);
            if (existing == null) return ResponseEntity.status(404).body(Map.of("error", "Service not found"));
            String operatorId = sessions.getUserId(sessionId);

            // Cancel all non-terminal bookings for this service
            List<Map<String, Object>> bookings = firestore.listBookingsByService(code);
            for (Map<String, Object> booking : bookings) {
                String bStatus = (String) booking.get("status");
                if ("CANCELLED".equals(bStatus) || "COMPLETED".equals(bStatus) || "REJECTED".equals(bStatus)) continue;
                String bCode = (String) booking.get("booking_reference_code");
                String clientId = (String) booking.get("client_id");
                firestore.updateBookingStatus(bCode, "CANCELLED");
                List<Map<String, Object>> recipients = new ArrayList<>();
                if (clientId != null) recipients.add(Map.of("user_id", clientId));
                recipients.add(Map.of("user_id", operatorId));
                notifications.trigger("BOOKING_CANCELLED", recipients,
                        Map.of("title", "Booking Cancelled",
                                "body", "Booking " + bCode + " was cancelled because service " + code + " was deleted.",
                                "metadata", Map.of("booking_reference_code", bCode)));
            }

            firestore.deleteService(code);

            notifications.trigger("SERVICE_DELETED",
                    List.of(Map.of("user_id", operatorId)),
                    Map.of("title", "Service Deleted",
                            "body", "Service " + code + " has been deleted.",
                            "metadata", Map.of("service_access_code", code)));

            return ResponseEntity.ok(Map.of("status", "deleted", "active_bookings", 0));
        } catch (Exception e) {
            return ResponseEntity.status(500).body(Map.of("error", e.getMessage()));
        }
    }

    // ── POST /services/{code}/owners ──
    @PostMapping("/{code}/owners")
    public ResponseEntity<?> addOwner(@PathVariable String code,
                                       @RequestBody Map<String, Object> body,
                                       @CookieValue(value = "wcds_session", required = false) String sessionId) {
        try {
            String operatorId = (String) body.get("operator_id");
            firestore.addServiceOwner(code, operatorId);
            return ResponseEntity.ok(Map.of("status", "added"));
        } catch (Exception e) {
            return ResponseEntity.status(500).body(Map.of("error", e.getMessage()));
        }
    }

    // ── DELETE /services/{code}/owners/{operatorId} ──
    @DeleteMapping("/{code}/owners/{operatorId}")
    public ResponseEntity<?> removeOwner(@PathVariable String code,
                                          @PathVariable String operatorId,
                                          @CookieValue(value = "wcds_session", required = false) String sessionId) {
        try {
            firestore.removeServiceOwner(code, operatorId);
            return ResponseEntity.ok(Map.of("status", "removed"));
        } catch (Exception e) {
            return ResponseEntity.status(500).body(Map.of("error", e.getMessage()));
        }
    }

    // ── POST /services/{code}/discount-codes ──
    @PostMapping("/{code}/discount-codes")
    public ResponseEntity<?> createDiscountCode(@PathVariable String code,
                                                 @RequestBody Map<String, Object> body,
                                                 @CookieValue(value = "wcds_session", required = false) String sessionId) {
        try {
            Map<String, Object> data = new HashMap<>(body);
            data.put("service_access_code", code);
            data.put("uses_count", 0);
            data.put("active", true);
            data.put("created_at", Instant.now().toString());
            String dcId = (String) data.get("code");
            firestore.createDiscountCode(data);
            return ResponseEntity.status(201).body(Map.of("discount_code_id", dcId));
        } catch (Exception e) {
            return ResponseEntity.status(500).body(Map.of("error", e.getMessage()));
        }
    }

    // ── GET /services/{code}/discount-codes ──
    @GetMapping("/{code}/discount-codes")
    public ResponseEntity<?> listDiscountCodes(@PathVariable String code,
                                                @CookieValue(value = "wcds_session", required = false) String sessionId) {
        try {
            List<Map<String, Object>> codes = firestore.listDiscountCodes(code);
            return ResponseEntity.ok(Map.of("discount_codes", codes));
        } catch (Exception e) {
            return ResponseEntity.status(500).body(Map.of("error", e.getMessage()));
        }
    }

    // ── DELETE /services/{code}/discount-codes/{dcCode} ──
    @DeleteMapping("/{code}/discount-codes/{dcCode}")
    public ResponseEntity<?> deactivateDiscountCode(@PathVariable String code,
                                                     @PathVariable String dcCode,
                                                     @CookieValue(value = "wcds_session", required = false) String sessionId) {
        try {
            firestore.deactivateDiscountCode(dcCode);
            return ResponseEntity.ok(Map.of("status", "deactivated"));
        } catch (Exception e) {
            return ResponseEntity.status(500).body(Map.of("error", e.getMessage()));
        }
    }

    // ── POST /discount-codes/validate ──
    @PostMapping("/../../discount-codes/validate")
    public ResponseEntity<?> validateDiscountCode(@RequestBody Map<String, Object> body,
                                                   @CookieValue(value = "wcds_session", required = false) String sessionId) {
        try {
            String dcCode = (String) body.get("code");
            String serviceCode = (String) body.get("service_access_code");
            Map<String, Object> dc = firestore.getDiscountCode(dcCode);
            if (dc == null) {
                return ResponseEntity.ok(Map.of("valid", false, "reason", "not_found"));
            }
            if (!serviceCode.equals(dc.get("service_access_code"))) {
                return ResponseEntity.ok(Map.of("valid", false, "reason", "wrong_service"));
            }
            Boolean active = (Boolean) dc.getOrDefault("active", true);
            if (!active) {
                return ResponseEntity.ok(Map.of("valid", false, "reason", "max_uses_reached"));
            }
            String expiresAt = (String) dc.get("expires_at");
            if (expiresAt != null && Instant.parse(expiresAt).isBefore(Instant.now())) {
                return ResponseEntity.ok(Map.of("valid", false, "reason", "expired"));
            }
            Object maxUses = dc.get("max_uses");
            Object usesCount = dc.getOrDefault("uses_count", 0L);
            if (maxUses != null) {
                long max = ((Number) maxUses).longValue();
                long uses = ((Number) usesCount).longValue();
                if (uses >= max) {
                    return ResponseEntity.ok(Map.of("valid", false, "reason", "max_uses_reached"));
                }
            }
            return ResponseEntity.ok(Map.of(
                    "valid", true,
                    "discount_percent", dc.get("discount_percent"),
                    "expires_at", expiresAt != null ? expiresAt : null
            ));
        } catch (Exception e) {
            return ResponseEntity.status(500).body(Map.of("error", e.getMessage()));
        }
    }

}

