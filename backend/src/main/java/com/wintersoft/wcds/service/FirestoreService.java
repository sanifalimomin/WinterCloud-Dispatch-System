package com.wintersoft.wcds.service;

import com.google.api.core.ApiFuture;
import com.google.cloud.firestore.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.concurrent.ExecutionException;


@Service
public class FirestoreService {

    private final Firestore db;

    @Autowired
    public FirestoreService(Firestore db) {
        this.db = db;
    }

    public List<Map<String, Object>> listServices(String status) throws ExecutionException, InterruptedException {
        Query query = db.collection("services");
        if (status != null && !status.isBlank()) {
            query = query.whereEqualTo("status", status);
        }
        return docsToList(query.get().get());
    }

    public Map<String, Object> getService(String code) throws ExecutionException, InterruptedException {
        DocumentSnapshot doc = db.collection("services").document(code).get().get();
        return doc.exists() ? doc.getData() : null;
    }

    public String createService(Map<String, Object> data) throws ExecutionException, InterruptedException {
        String code = (String) data.get("service_access_code");
        db.collection("services").document(code).set(data).get();
        return code;
    }

    public void updateService(String code, Map<String, Object> updates) throws ExecutionException, InterruptedException {
        db.collection("services").document(code).update(updates).get();
    }

    public void deleteService(String code) throws ExecutionException, InterruptedException {
        db.collection("services").document(code).delete().get();
    }

    public void addServiceOwner(String code, String operatorId) throws ExecutionException, InterruptedException {
        db.collection("services").document(code)
                .update("owner_ids", FieldValue.arrayUnion(operatorId)).get();
    }

    public void removeServiceOwner(String code, String operatorId) throws ExecutionException, InterruptedException {
        db.collection("services").document(code)
                .update("owner_ids", FieldValue.arrayRemove(operatorId)).get();
    }

    public String createDiscountCode(Map<String, Object> data) throws ExecutionException, InterruptedException {
        String code = (String) data.get("code");
        db.collection("discount_codes").document(code).set(data).get();
        return code;
    }

    public List<Map<String, Object>> listDiscountCodes(String serviceCode) throws ExecutionException, InterruptedException {
        Query query = db.collection("discount_codes").whereEqualTo("service_access_code", serviceCode);
        return docsToList(query.get().get());
    }

    public Map<String, Object> getDiscountCode(String code) throws ExecutionException, InterruptedException {
        DocumentSnapshot doc = db.collection("discount_codes").document(code).get().get();
        return doc.exists() ? doc.getData() : null;
    }

    public void deactivateDiscountCode(String code) throws ExecutionException, InterruptedException {
        db.collection("discount_codes").document(code).update("active", false).get();
    }

    public void incrementDiscountUse(String code) throws ExecutionException, InterruptedException {
        db.collection("discount_codes").document(code)
                .update("uses_count", FieldValue.increment(1)).get();
    }

    public String createBooking(Map<String, Object> data) throws ExecutionException, InterruptedException {
        String code = (String) data.get("booking_reference_code");
        db.collection("bookings").document(code).set(data).get();
        return code;
    }

    public Map<String, Object> getBooking(String code) throws ExecutionException, InterruptedException {
        DocumentSnapshot doc = db.collection("bookings").document(code).get().get();
        return doc.exists() ? doc.getData() : null;
    }

    public List<Map<String, Object>> listBookings(String role, String userId,
                                                   String statusFilter, String dateFilter)
            throws ExecutionException, InterruptedException {
        Query query = db.collection("bookings");
        if ("CLIENT".equals(role)) {
            query = query.whereEqualTo("client_id", userId);
        } else if ("OPERATOR".equals(role)) {
            query = query.whereEqualTo("operator_id", userId);
        }
        if (statusFilter != null && !statusFilter.isBlank()) {
            query = query.whereEqualTo("status", statusFilter);
        }
        if (dateFilter != null && !dateFilter.isBlank()) {
            query = query.whereEqualTo("date", dateFilter);
        }
        return docsToList(query.get().get());
    }

    public List<Map<String, Object>> listBookingsByService(String serviceCode)
            throws ExecutionException, InterruptedException {
        return docsToList(db.collection("bookings")
                .whereEqualTo("service_access_code", serviceCode)
                .get().get());
    }

    public void updateBookingStatus(String code, String status) throws ExecutionException, InterruptedException {
        db.collection("bookings").document(code).update(
                "status", status,
                "updated_at", new Date()
        ).get();
    }

    public void updateBooking(String code, Map<String, Object> updates) throws ExecutionException, InterruptedException {
        updates.put("updated_at", new Date());
        db.collection("bookings").document(code).update(updates).get();
    }

    public void appendStatusNote(String code, Map<String, Object> note) throws ExecutionException, InterruptedException {
        db.collection("bookings").document(code).update(
                "status_notes", FieldValue.arrayUnion(note)
        ).get();
    }

    public int countIssueTickets(String userId) throws ExecutionException, InterruptedException {
        return (int) db.collection("issue_tickets")
                .whereArrayContains("participant_ids", userId)
                .get().get().size();
    }

    public void deleteBooking(String code) throws ExecutionException, InterruptedException {
        db.collection("bookings").document(code).delete().get();
    }

    public String createFeedback(Map<String, Object> data) throws ExecutionException, InterruptedException {
        String id = (String) data.get("feedback_id");
        db.collection("feedback").document(id).set(data).get();
        return id;
    }

    public List<Map<String, Object>> listFeedback(String serviceCode) throws ExecutionException, InterruptedException {
        Query query = db.collection("feedback").whereEqualTo("service_access_code", serviceCode);
        return docsToList(query.get().get());
    }

    public List<Map<String, Object>> listFeedbackByOperator(String operatorId) throws ExecutionException, InterruptedException {
        Query query = db.collection("feedback").whereEqualTo("operator_id", operatorId);
        return docsToList(query.get().get());
    }

    public List<Map<String, Object>> listFeedbackByClient(String clientId) throws ExecutionException, InterruptedException {
        Query query = db.collection("feedback").whereEqualTo("client_id", clientId);
        return docsToList(query.get().get());
    }

    public void createSession(String sessionId, String userId, String role, String email, long expiresAtEpochSec)
            throws ExecutionException, InterruptedException {
        db.collection("sessions").document(sessionId).set(Map.of(
                "user_id",    userId,
                "role",       role,
                "email",      email,
                "expires_at", expiresAtEpochSec
        )).get();
    }

    public Map<String, Object> getSession(String sessionId) throws ExecutionException, InterruptedException {
        DocumentSnapshot doc = db.collection("sessions").document(sessionId).get().get();
        if (!doc.exists()) return null;
        Map<String, Object> data = doc.getData();
        Long expiresAt = (Long) data.get("expires_at");
        if (expiresAt != null && System.currentTimeMillis() / 1000 > expiresAt) {
            doc.getReference().delete();
            return null;
        }
        return data;
    }

    public void deleteSession(String sessionId) throws ExecutionException, InterruptedException {
        db.collection("sessions").document(sessionId).delete().get();
    }

    private List<Map<String, Object>> docsToList(QuerySnapshot snapshot) {
        List<Map<String, Object>> result = new ArrayList<>();
        for (QueryDocumentSnapshot doc : snapshot.getDocuments()) {
            result.add(doc.getData());
        }
        return result;
    }
}
