package com.wintersoft.wcds.chatbot.service;

import com.google.cloud.firestore.DocumentSnapshot;
import com.google.cloud.firestore.Firestore;
import com.google.cloud.firestore.FirestoreOptions;
import com.wintersoft.wcds.model.Booking;
import com.wintersoft.wcds.model.Service;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ExecutionException;

public class FirestoreService {
    
    private static final Logger logger = LoggerFactory.getLogger(FirestoreService.class);
    private final Firestore firestore;
    private static final String SERVICES_COLLECTION = "services";
    private static final String BOOKINGS_COLLECTION = "bookings";
    
    public FirestoreService() {
        String projectId = System.getenv().getOrDefault("GCP_PROJECT_ID", "");
        String databaseId = firstEnv("FIRESTORE_DATABASE", "FIRESTORE_DATABASE_ID", "(default)");

        this.firestore = FirestoreOptions.newBuilder()
            .setProjectId(projectId)
            .setDatabaseId(databaseId)
            .build()
            .getService();
    }

    private static String firstEnv(String k1, String k2, String defaultVal) {
        String v = System.getenv(k1);
        if (v != null && !v.isBlank()) return v;
        v = System.getenv(k2);
        if (v != null && !v.isBlank()) return v;
        return defaultVal;
    }

    private static String str(Map<String, Object> data, String... keys) {
        for (String k : keys) {
            Object v = data.get(k);
            if (v != null) return v.toString();
        }
        return null;
    }
    
    public Service getService(String serviceAccessCode) {
        try {
            DocumentSnapshot document = firestore.collection(SERVICES_COLLECTION)
                .document(serviceAccessCode)
                .get()
                .get();
            
            if (!document.exists()) {
                logger.warn("Service not found: {}", serviceAccessCode);
                return null;
            }
            
            Map<String, Object> data = document.getData();
            if (data == null) {
                return null;
            }

            Object hourly = data.get("hourly_rate");
            if (hourly == null) hourly = data.get("hourlyRate");
            BigDecimal hourlyRate = hourly != null ? new BigDecimal(hourly.toString()) : BigDecimal.ZERO;

            String availability = str(data, "availability");
            if (availability == null) availability = "Not specified";

            return new Service(
                document.getId(),
                str(data, "name"),
                str(data, "description"),
                hourlyRate,
                str(data, "discount_code", "discountCode"),
                availability
            );
            
        } catch (InterruptedException | ExecutionException e) {
            logger.error("Error getting service from Firestore", e);
            Thread.currentThread().interrupt();
            return null;
        }
    }

    public Map<String, Object> getServiceDataForChatbot(String serviceAccessCode) {
        Service s = getService(serviceAccessCode);
        if (s == null) {
            return null;
        }
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("code", s.serviceAccessCode());
        out.put("name", s.name() != null ? s.name() : "");
        out.put("description", s.description() != null ? s.description() : "");
        out.put("hourly_rate", s.hourlyRate() != null ? s.hourlyRate().toString() : "");
        out.put("availability", s.availability() != null ? s.availability() : "");
        out.put("discount_code", s.discountCode() != null ? s.discountCode() : "");
        return out;
    }

    public Booking getBooking(String bookingReferenceCode) {
        try {
            DocumentSnapshot document = firestore.collection(BOOKINGS_COLLECTION)
                .document(bookingReferenceCode)
                .get()
                .get();
            
            if (!document.exists()) {
                logger.warn("Booking not found: {}", bookingReferenceCode);
                return null;
            }
            
            Map<String, Object> data = document.getData();
            if (data == null) {
                return null;
            }

            String dateStr = str(data, "date");
            String timeStr = str(data, "time");
            String statusStr = str(data, "status");
            if (dateStr == null || timeStr == null || statusStr == null) {
                logger.warn("Booking {} missing required fields (date/time/status)", document.getId());
                return null;
            }

            String created = str(data, "created_at", "createdAt");
            String updated = str(data, "updated_at", "updatedAt");

            String bookingRef = str(data, "booking_reference_code", "bookingReferenceCode");
            if (bookingRef == null) bookingRef = document.getId();

            return new Booking(
                bookingRef,
                str(data, "client_id", "clientID"),
                str(data, "service_access_code", "serviceAccessCode"),
                LocalDate.parse(dateStr),
                LocalTime.parse(timeStr),
                Booking.BookingStatus.valueOf(statusStr.toUpperCase()),
                str(data, "operator_id", "operatorID"),
                created != null ? Instant.parse(created) : null,
                updated != null ? Instant.parse(updated) : null
            );
            
        } catch (InterruptedException | ExecutionException e) {
            logger.error("Error getting booking from Firestore", e);
            Thread.currentThread().interrupt();
            return null;
        }
    }

    public Map<String, Object> getBookingDataForChatbot(String bookingReferenceCode) {
        try {
            DocumentSnapshot document = firestore.collection(BOOKINGS_COLLECTION)
                    .document(bookingReferenceCode)
                    .get()
                    .get();

            if (!document.exists()) {
                logger.warn("Booking not found (chatbot map): {}", bookingReferenceCode);
                return null;
            }

            Map<String, Object> data = document.getData();
            if (data == null) {
                return null;
            }

            String ref = str(data, "booking_reference_code", "bookingReferenceCode");
            if (ref == null || ref.isBlank()) {
                ref = document.getId();
            }

            Map<String, Object> out = new LinkedHashMap<>();
            out.put("reference", ref);
            out.put("service_code", nullToEmpty(str(data, "service_access_code", "serviceAccessCode")));
            out.put("date", nullToEmpty(str(data, "date")));
            out.put("time", nullToEmpty(str(data, "time")));
            out.put("status", nullToEmpty(str(data, "status")));
            out.put("operator", nullToEmpty(str(data, "operator_id", "operatorID")));
            String created = str(data, "created_at", "createdAt");
            out.put("booked_on", created != null ? created : "");
            return out;
        } catch (InterruptedException | ExecutionException e) {
            logger.error("Error getting booking map from Firestore", e);
            Thread.currentThread().interrupt();
            return null;
        }
    }

    private static String nullToEmpty(String s) {
        return s != null ? s : "";
    }
}
