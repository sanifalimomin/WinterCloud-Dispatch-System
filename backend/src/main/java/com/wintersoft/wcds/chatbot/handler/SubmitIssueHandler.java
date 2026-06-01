package com.wintersoft.wcds.chatbot.handler;

import com.wintersoft.wcds.chatbot.ChatbotRequestAuth;
import com.wintersoft.wcds.chatbot.model.DialogflowRequest;
import com.wintersoft.wcds.chatbot.model.DialogflowResponse;
import com.wintersoft.wcds.chatbot.service.FirestoreService;
import com.wintersoft.wcds.chatbot.service.IssueTicketService;
import com.wintersoft.wcds.chatbot.service.SessionService;
import com.wintersoft.wcds.model.Booking;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class SubmitIssueHandler implements IntentHandler {

    private static final Logger logger = LoggerFactory.getLogger(SubmitIssueHandler.class);
    private final FirestoreService firestoreService = new FirestoreService();
    private final IssueTicketService issueTicketService = new IssueTicketService();
    private final SessionService sessionService = new SessionService();
    private static final Pattern BOOKING_REF_PATTERN = Pattern.compile("\\bBK-?[A-Z0-9]{8}\\b");
    
    @Override
    public DialogflowResponse handle(DialogflowRequest request) {
        try {
            if (ChatbotRequestAuth.isGuestOrMissingUserType(request)) {
                return DialogflowResponse.error(
                        "SubmitIssue", ChatbotRequestAuth.SIGN_IN_REQUIRED_FOR_PROTECTED_INTENT, Map.of());
            }

            String bookingReferenceCode = normalizeBookingReference(extractParameter(request, "bookingReferenceCode"));
            String issueMessage = extractParameter(request, "issueMessage");

            if (bookingReferenceCode == null) {
                bookingReferenceCode = extractBookingReference(request);
            }

            if (bookingReferenceCode == null || issueMessage == null || issueMessage.isBlank()) {
                return DialogflowResponse.error("SubmitIssue",
                    "Please provide both a booking reference code and your issue message."
                    , Map.of()
                );
            }

            Booking booking = firestoreService.getBooking(bookingReferenceCode);

            if (booking == null) {
                String responseText = String.format(
                    "Sorry, I couldn't find a booking with reference code %s. Please verify the code and try again.",
                    bookingReferenceCode
                );
                saveSession(request, "submit issue for " + bookingReferenceCode, responseText);
                return DialogflowResponse.error("SubmitIssue", responseText, Map.of(
                    "booking_reference", bookingReferenceCode
                ));
            }

            String issueTicketID = issueTicketService.createIssueTicket(bookingReferenceCode, issueMessage);

            String responseText = String.format("""
                Your issue has been submitted successfully!

                🎫 Issue Ticket ID: %s
                📋 Booking Reference: %s

                A dispatch operator will be assigned to your issue shortly and will contact you.
                You can check the status of your issue in your account dashboard.""",
                issueTicketID, bookingReferenceCode
            );

            saveSession(request,
                "submit issue for " + bookingReferenceCode + ": " + issueMessage,
                responseText
            );

            return DialogflowResponse.success("SubmitIssue", responseText, Map.of(
                "issue_ticket_id", issueTicketID,
                "booking_reference", bookingReferenceCode,
                "status", "submitted"
            ));

        } catch (Exception e) {
            logger.error("Error handling SubmitIssue intent", e);
            return DialogflowResponse.error("SubmitIssue",
                "Sorry, I encountered an error submitting your issue. Please try again or contact support.",
                Map.of()
            );
        }
    }
    
    private String extractParameter(DialogflowRequest request, String paramName) {
        if (request.sessionInfo() != null && request.sessionInfo().parameters() != null) {
            Object value = request.sessionInfo().parameters().get(paramName);
            return value != null ? value.toString() : null;
        }
        return null;
    }

    private String extractBookingReference(DialogflowRequest request) {
        if (request == null) return null;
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
            return extractBookingReferenceFromText(sb.toString());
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
        String candidate = value.trim().toUpperCase().replaceAll("[^A-Z0-9-]", "");
        if (candidate.startsWith("BK") && !candidate.startsWith("BK-") && candidate.length() == 10) {
            candidate = "BK-" + candidate.substring(2);
        }
        return BOOKING_REF_PATTERN.matcher(candidate).matches() ? candidate : null;
    }
    
    private void saveSession(DialogflowRequest request, String userMessage, String botResponse) {
        String sessionID = extractSessionID(request.resolveSessionResource());
        String userID = extractParameter(request, "userID");
        String userType = extractParameter(request, "userType");
        
        sessionService.saveConversationTurn(
            sessionID, userID, userMessage, botResponse, "SubmitIssue", userType
        );
    }
    
    private String extractSessionID(String sessionPath) {
        if (sessionPath == null || sessionPath.isEmpty()) return "unknown";
        String[] parts = sessionPath.split("/");
        return parts[parts.length - 1];
    }
}
