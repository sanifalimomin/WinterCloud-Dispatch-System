package com.wintersoft.wcds.controller;

import com.wintersoft.wcds.service.FirestoreService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.util.Map;

@RestController
@RequestMapping("/discount-codes")
public class DiscountCodeController {

    private final FirestoreService firestore;

    public DiscountCodeController(FirestoreService firestore) {
        this.firestore = firestore;
    }

    // ── POST /discount-codes/validate ──
    @PostMapping("/validate")
    public ResponseEntity<?> validate(@RequestBody Map<String, Object> body,
                                       @RequestHeader("Authorization") String authToken) {
        try {
            String dcCode = (String) body.get("code");
            String serviceCode = (String) body.get("service_access_code");

            Map<String, Object> dc = firestore.getDiscountCode(dcCode);
            if (dc == null) return ResponseEntity.ok(Map.of("valid", false, "reason", "not_found"));

            if (!serviceCode.equals(dc.get("service_access_code")))
                return ResponseEntity.ok(Map.of("valid", false, "reason", "wrong_service"));

            Boolean active = (Boolean) dc.getOrDefault("active", true);
            if (!active) return ResponseEntity.ok(Map.of("valid", false, "reason", "max_uses_reached"));

            String expiresAt = (String) dc.get("expires_at");
            if (expiresAt != null && Instant.parse(expiresAt).isBefore(Instant.now()))
                return ResponseEntity.ok(Map.of("valid", false, "reason", "expired"));

            Object maxUses = dc.get("max_uses");
            if (maxUses != null) {
                long max = ((Number) maxUses).longValue();
                long uses = ((Number) dc.getOrDefault("uses_count", 0L)).longValue();
                if (uses >= max) return ResponseEntity.ok(Map.of("valid", false, "reason", "max_uses_reached"));
            }

            return ResponseEntity.ok(Map.of(
                    "valid", true,
                    "discount_percent", dc.get("discount_percent"),
                    "expires_at", expiresAt != null ? expiresAt : ""
            ));
        } catch (Exception e) {
            return ResponseEntity.status(500).body(Map.of("error", e.getMessage()));
        }
    }
}
