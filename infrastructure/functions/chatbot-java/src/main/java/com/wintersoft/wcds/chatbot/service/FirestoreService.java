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
import java.util.Map;
import java.util.concurrent.ExecutionException;

public class FirestoreService {

    private static final Logger logger = LoggerFactory.getLogger(FirestoreService.class);
    private final Firestore firestore;
    private static final String SERVICES_COLLECTION = "services";
    private static final String BOOKINGS_COLLECTION = "bookings";

    public FirestoreService() {
        String projectId = System.getenv().getOrDefault("GCP_PROJECT_ID", "");
        String databaseId = System.getenv().getOrDefault("FIRESTORE_DATABASE_ID", "(default)");

        this.firestore = FirestoreOptions.newBuilder()
            .setProjectId(projectId)
            .setDatabaseId(databaseId)
            .build()
            .getService();
    }

    public Service getService(String serviceAccessCode) {
        try {
            DocumentSnapshot document = firestore.collection(SERVICES_COLLECTION)
                .document(serviceAccessCode)
                .get()
                .get();

            if (!document.exists()) return null;

            Map<String, Object> data = document.getData();
            if (data == null) return null;

            return new Service(
                serviceAccessCode,
                (String) data.get("name"),
                (String) data.get("description"),
                data.get("hourlyRate") != null ? new BigDecimal(data.get("hourlyRate").toString()) : null,
                (String) data.get("discountCode"),
                (String) data.get("availability")
            );
        } catch (InterruptedException | ExecutionException e) {
            logger.error("Error fetching service: {}", serviceAccessCode, e);
            return null;
        }
    }

    public Booking getBooking(String bookingReferenceCode) {
        try {
            DocumentSnapshot document = firestore.collection(BOOKINGS_COLLECTION)
                .document(bookingReferenceCode)
                .get()
                .get();

            if (!document.exists()) return null;

            Map<String, Object> data = document.getData();
            if (data == null) return null;

            return new Booking(
                bookingReferenceCode,
                (String) data.get("clientID"),
                (String) data.get("serviceAccessCode"),
                data.get("date") != null ? LocalDate.parse(data.get("date").toString()) : null,
                data.get("time") != null ? LocalTime.parse(data.get("time").toString()) : null,
                data.get("status") != null ? Booking.BookingStatus.valueOf(data.get("status").toString()) : null,
                (String) data.get("operatorID"),
                data.get("createdAt") != null ? Instant.parse(data.get("createdAt").toString()) : null,
                data.get("updatedAt") != null ? Instant.parse(data.get("updatedAt").toString()) : null
            );
        } catch (InterruptedException | ExecutionException e) {
            logger.error("Error fetching booking: {}", bookingReferenceCode, e);
            return null;
        }
    }
}
