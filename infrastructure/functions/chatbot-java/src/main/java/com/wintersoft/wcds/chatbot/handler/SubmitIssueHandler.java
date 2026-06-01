package com.wintersoft.wcds.chatbot.handler;

import com.wintersoft.wcds.chatbot.model.DialogflowRequest;
import com.wintersoft.wcds.chatbot.model.DialogflowResponse;
import com.wintersoft.wcds.chatbot.service.FirestoreService;
import com.wintersoft.wcds.chatbot.service.PubSubService;
import com.wintersoft.wcds.chatbot.service.SessionService;
import com.wintersoft.wcds.model.Booking;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.UUID;

public class SubmitIssueHandler implements IntentHandler {

    private static final Logger logger = LoggerFactory.getLogger(SubmitIssueHandler.class);
    private final FirestoreService firestoreService = new FirestoreService();
    private final PubSubService pubSubService = new PubSubService();
    private final SessionService sessionService = new SessionService();

    @Override
    public DialogflowResponse handle(DialogflowRequest request) {
        try {
            String bookingReferenceCode = extractParameter(request, "bookingReferenceCode");
            String issueMessage = extractParameter(request, "issueMessage");

            if (bookingReferenceCode == null || issueMessage == null) {
                return DialogflowResponse.text(
                    "Please provide both a booking reference code and your issue message."
                );
            }

            Booking booking = firestoreService.getBooking(bookingReferenceCode);

            if (booking == null) {
                String responseText = String.format(
                    "Sorry, I couldn't find a booking with reference code %s. Please verify the code and try again.",
                    bookingReferenceCode
                );
                saveSession(request, "submit issue for " + bookingReferenceCode, responseText);
                return DialogflowResponse.text(responseText);
            }

            String issueTicketID = UUID.randomUUID().toString();
            String userID = extractParameter(request, "userID");

            pubSubService.publishIssue(
                issueTicketID,
                bookingReferenceCode,
                userID != null ? userID : booking.clientID(),
                booking.serviceAccessCode(),
                issueMessage
            );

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

            return DialogflowResponse.text(responseText);

        } catch (Exception e) {
            logger.error("Error handling SubmitIssue intent", e);
            return DialogflowResponse.error(
                "Sorry, I encountered an error submitting your issue. Please try again or contact support."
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

    private void saveSession(DialogflowRequest request, String userMessage, String botResponse) {
        String sessionID = extractSessionID(request.session());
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
