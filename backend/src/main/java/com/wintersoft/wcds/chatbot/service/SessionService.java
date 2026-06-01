package com.wintersoft.wcds.chatbot.service;

import com.google.cloud.firestore.Firestore;
import com.google.cloud.firestore.FirestoreOptions;
import com.google.cloud.firestore.SetOptions;
import com.google.cloud.Timestamp;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.HashMap;
import java.util.Map;

public class SessionService {
    
    private static final Logger logger = LoggerFactory.getLogger(SessionService.class);
    private final Firestore firestore;
    
    public SessionService() {
        this.firestore = FirestoreOptions.getDefaultInstance().getService();
    }
    
    public void saveConversationTurn(String sessionID, String userID, 
                                    String userMessage, String botResponse, 
                                    String intent, String userType) {
        try {
            Map<String, Object> conversationTurn = new HashMap<>();
            conversationTurn.put("timestamp", Timestamp.now());
            conversationTurn.put("userMessage", userMessage);
            conversationTurn.put("botResponse", botResponse);
            conversationTurn.put("intent", intent);
            
            var sessionRef = firestore.collection("sessions").document(sessionID);
            var sessionDoc = sessionRef.get().get();
            
            Instant now = Instant.now();
            Instant expiresAt = now.plus(24, ChronoUnit.HOURS);
            
            if (sessionDoc.exists()) {
                Map<String, Object> updates = new HashMap<>();
                updates.put("conversationHistory", 
                    com.google.cloud.firestore.FieldValue.arrayUnion(conversationTurn));
                updates.put("metadata.lastIntent", intent);
                updates.put("updatedAt", Timestamp.now());
                
                sessionRef.update(updates);
            } else {
                Map<String, Object> sessionData = new HashMap<>();
                sessionData.put("sessionID", sessionID);
                sessionData.put("userID", userID != null ? userID : "anonymous");
                sessionData.put("conversationHistory", java.util.List.of(conversationTurn));
                sessionData.put("createdAt", Timestamp.now());
                sessionData.put("expiresAt", Timestamp.ofTimeSecondsAndNanos(
                    expiresAt.getEpochSecond(), expiresAt.getNano()));
                
                Map<String, Object> metadata = new HashMap<>();
                metadata.put("userType", userType != null ? userType : "guest");
                metadata.put("lastIntent", intent);
                metadata.put("context", new HashMap<>());
                sessionData.put("metadata", metadata);
                
                sessionRef.set(sessionData);
            }
            
            logger.info("Saved conversation turn for session: {}", sessionID);
            
        } catch (Exception e) {
            logger.error("Error saving session data", e);
        }
    }
}
