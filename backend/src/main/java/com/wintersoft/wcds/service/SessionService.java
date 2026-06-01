package com.wintersoft.wcds.service;

import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;

import java.util.Map;

@Service
public class SessionService {

    private final FirestoreService firestore;

    public SessionService(FirestoreService firestore) {
        this.firestore = firestore;
    }

    public Map<String, Object> validate(String sessionId) {
        if (sessionId == null || sessionId.isBlank()) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "No session");
        }
        try {
            Map<String, Object> session = firestore.getSession(sessionId);
            if (session == null) {
                throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Session expired or invalid");
            }
            return session;
        } catch (ResponseStatusException e) {
            throw e;
        } catch (Exception e) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Session lookup failed");
        }
    }

    public String getUserId(String sessionId) {
        return (String) validate(sessionId).get("user_id");
    }

    public void invalidate(String sessionId) {
        if (sessionId == null || sessionId.isBlank()) return;
        try {
            firestore.deleteSession(sessionId);
        } catch (Exception ignored) {}
    }
}
