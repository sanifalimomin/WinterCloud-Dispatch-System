package com.wintersoft.wcds.chatbot.handler;

import com.wintersoft.wcds.chatbot.ChatbotRequestAuth;
import com.wintersoft.wcds.chatbot.model.DialogflowRequest;
import com.wintersoft.wcds.chatbot.model.DialogflowResponse;
import com.wintersoft.wcds.chatbot.service.FirestoreService;
import com.wintersoft.wcds.chatbot.service.SessionService;
import com.wintersoft.wcds.model.Booking;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class BookingLookupHandler implements IntentHandler {
    
    private static final Logger logger = LoggerFactory.getLogger(BookingLookupHandler.class);
    private final FirestoreService firestoreService = new FirestoreService();
    private final SessionService sessionService = new SessionService();
    
    private static final Map<Booking.BookingStatus, String> STATUS_EMOJI = Map.of(
        Booking.BookingStatus.PENDING, "⏳",
        Booking.BookingStatus.ACCEPTED, "✅",
        Booking.BookingStatus.REJECTED, "❌",
        Booking.BookingStatus.IN_PROGRESS, "🚧",
        Booking.BookingStatus.COMPLETED, "✔️"
    );
    private static final Pattern BOOKING_REF_PATTERN = Pattern.compile("BK-?[A-Z0-9]{8}");
    
    @Override
    public DialogflowResponse handle(DialogflowRequest request) {
        try {
            if (ChatbotRequestAuth.isGuestOrMissingUserType(request)) {
                return DialogflowResponse.error(
                        "BookingLookup", ChatbotRequestAuth.SIGN_IN_REQUIRED_FOR_PROTECTED_INTENT, Map.of());
            }

            String bookingReferenceCode = extractBookingReferenceFromParameters(request);
            if (bookingReferenceCode == null || bookingReferenceCode.isEmpty()) {
                bookingReferenceCode = extractBookingReference(request);
            }
            
            if (bookingReferenceCode == null || bookingReferenceCode.isEmpty()) {
                return DialogflowResponse.error("BookingLookup",
                    "Please provide a valid booking reference code (e.g., BK-5DA235E4)."
                , Map.of());
            }

            logger.info("BookingLookup resolved referenceCode={}, rawText={}, hasSessionParams={}, hasIntentParams={}",
                bookingReferenceCode,
                request.text(),
                request.sessionInfo() != null && request.sessionInfo().parameters() != null,
                request.intentInfo() != null && request.intentInfo().parameters() != null);
            
            Booking booking = firestoreService.getBooking(bookingReferenceCode);
            
            if (booking == null) {
                String responseText = String.format(
                    "Sorry, I couldn't find a booking with reference code %s. Please check the code and try again.",
                    bookingReferenceCode
                );
                saveSession(request, "lookup booking " + bookingReferenceCode, responseText);
                return DialogflowResponse.error("BookingLookup", responseText, Map.of(
                    "reference", bookingReferenceCode
                ));
            }
            
            String responseText = formatBookingResponse(booking);
            saveSession(request, "lookup booking " + bookingReferenceCode, responseText);
            
            return DialogflowResponse.success("BookingLookup", responseText, bookingData(booking));
            
        } catch (Exception e) {
            logger.error("Error handling BookingLookup intent", e);
            return DialogflowResponse.error("BookingLookup",
                "Sorry, I encountered an error looking up that booking. Please try again later.",
                Map.of()
            );
        }
    }
    
    private String formatBookingResponse(Booking booking) {
        String emoji = STATUS_EMOJI.getOrDefault(booking.status(), "📋");
        
        StringBuilder sb = new StringBuilder("Booking Details:\n\n");
        sb.append("🎫 Reference: ").append(booking.bookingReferenceCode()).append("\n");
        sb.append("🔖 Service Code: ").append(booking.serviceAccessCode()).append("\n");
        sb.append("📅 Date: ").append(booking.date()).append("\n");
        sb.append("🕐 Time: ").append(booking.time()).append("\n");
        sb.append(emoji).append(" Status: ").append(booking.status().name());
        
        if (booking.operatorID() != null && !booking.operatorID().isEmpty()) {
            sb.append("\n👤 Operator: ").append(booking.operatorID());
        }
        
        if (booking.createdAt() != null) {
            sb.append("\n📆 Booked on: ").append(booking.createdAt());
        }
        
        return sb.toString();
    }

    private String extractBookingReferenceFromParameters(DialogflowRequest request) {
        List<String> parameterNames = List.of(
            "bookingReferenceCode",
            "booking_reference_code",
            "bookingRef",
            "booking_ref",
            "reference",
            "referenceCode",
            "bookingId",
            "booking_id"
        );

        for (String name : parameterNames) {
            String fromSession = normalizeBookingReference(extractSessionParameter(request, name));
            if (fromSession != null) return fromSession;
        }

        if (request.intentInfo() != null && request.intentInfo().parameters() != null) {
            Map<String, DialogflowRequest.ParameterValue> params = request.intentInfo().parameters();
            for (String name : parameterNames) {
                DialogflowRequest.ParameterValue parameterValue = params.get(name);
                if (parameterValue == null) continue;

                String fromResolved = normalizeBookingReference(
                    parameterValue.resolvedValue() != null ? String.valueOf(parameterValue.resolvedValue()) : null
                );
                if (fromResolved != null) return fromResolved;

                String fromOriginal = normalizeBookingReference(parameterValue.originalValue());
                if (fromOriginal != null) return fromOriginal;
            }
        }

        return null;
    }

    private Map<String, Object> bookingData(Booking booking) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("reference", booking.bookingReferenceCode());
        data.put("service_code", booking.serviceAccessCode());
        data.put("date", booking.date() != null ? booking.date().toString() : "");
        data.put("time", booking.time() != null ? booking.time().toString() : "");
        data.put("status", booking.status() != null ? booking.status().name() : "");
        data.put("operator", booking.operatorID() != null ? booking.operatorID() : "");
        data.put("booked_on", booking.createdAt() != null ? booking.createdAt().toString() : "");
        return data;
    }
    
    private String extractSessionParameter(DialogflowRequest request, String paramName) {
        if (request.sessionInfo() != null && request.sessionInfo().parameters() != null) {
            Object value = request.sessionInfo().parameters().get(paramName);
            return value != null ? value.toString() : null;
        }
        return null;
    }

    private String extractBookingReference(DialogflowRequest request) {
        String rawText = request.text();
        String fromText = extractBookingReferenceFromText(rawText);
        if (fromText != null) return fromText;

        if (request.messages() != null && !request.messages().isEmpty()) {
            StringBuilder sb = new StringBuilder();
            for (DialogflowRequest.Message m : request.messages()) {
                if (m == null || m.text() == null || m.text().text() == null) continue;
                for (String t : m.text().text()) {
                    if (t != null) sb.append(t).append(' ');
                }
            }
            String fromMessages = extractBookingReferenceFromText(sb.toString());
            if (fromMessages != null) return fromMessages;
        }
        return null;
    }

    private String extractBookingReferenceFromText(String rawText) {
        if (rawText == null || rawText.isEmpty()) return null;
        Matcher matcher = BOOKING_REF_PATTERN.matcher(rawText.toUpperCase());
        if (matcher.find()) {
            return normalizeBookingReference(matcher.group());
        }
        return null;
    }

    private String normalizeBookingReference(String value) {
        if (value == null) return null;
        String candidate = value.trim().toUpperCase();
        if (candidate.isEmpty()) return null;
        candidate = candidate.replaceAll("[^A-Z0-9-]", "");
        if (candidate.startsWith("BK") && !candidate.startsWith("BK-") && candidate.length() == 10) {
            candidate = "BK-" + candidate.substring(2);
        }
        return BOOKING_REF_PATTERN.matcher(candidate).matches() ? candidate : null;
    }
    
    private void saveSession(DialogflowRequest request, String userMessage, String botResponse) {
        String sessionID = extractSessionID(request.resolveSessionResource());
        String userID = extractSessionParameter(request, "userID");
        String userType = extractSessionParameter(request, "userType");
        
        sessionService.saveConversationTurn(
            sessionID, userID, userMessage, botResponse, "BookingLookup", userType
        );
    }
    
    private String extractSessionID(String sessionPath) {
        if (sessionPath == null || sessionPath.isEmpty()) return "unknown";
        String[] parts = sessionPath.split("/");
        return parts[parts.length - 1];
    }
}
