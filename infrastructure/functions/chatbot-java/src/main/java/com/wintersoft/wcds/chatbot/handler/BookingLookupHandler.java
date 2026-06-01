package com.wintersoft.wcds.chatbot.handler;

import com.wintersoft.wcds.chatbot.model.DialogflowRequest;
import com.wintersoft.wcds.chatbot.model.DialogflowResponse;
import com.wintersoft.wcds.chatbot.service.FirestoreService;
import com.wintersoft.wcds.chatbot.service.SessionService;
import com.wintersoft.wcds.model.Booking;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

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

    @Override
    public DialogflowResponse handle(DialogflowRequest request) {
        try {
            String bookingReferenceCode = extractParameter(request, "bookingReferenceCode");

            if (bookingReferenceCode == null || bookingReferenceCode.isEmpty()) {
                return DialogflowResponse.text(
                    "Please provide a valid booking reference code (e.g., BK12345678)."
                );
            }

            Booking booking = firestoreService.getBooking(bookingReferenceCode);

            if (booking == null) {
                String responseText = String.format(
                    "Sorry, I couldn't find a booking with reference code %s. Please check the code and try again.",
                    bookingReferenceCode
                );
                saveSession(request, "lookup booking " + bookingReferenceCode, responseText);
                return DialogflowResponse.text(responseText);
            }

            String responseText = formatBookingResponse(booking);
            saveSession(request, "lookup booking " + bookingReferenceCode, responseText);

            return DialogflowResponse.text(responseText);

        } catch (Exception e) {
            logger.error("Error handling BookingLookup intent", e);
            return DialogflowResponse.error(
                "Sorry, I encountered an error looking up that booking. Please try again later."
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
            sessionID, userID, userMessage, botResponse, "BookingLookup", userType
        );
    }

    private String extractSessionID(String sessionPath) {
        if (sessionPath == null || sessionPath.isEmpty()) return "unknown";
        String[] parts = sessionPath.split("/");
        return parts[parts.length - 1];
    }
}
