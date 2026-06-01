package com.wintersoft.wcds.chatbot.handler;

import com.wintersoft.wcds.chatbot.model.DialogflowRequest;
import com.wintersoft.wcds.chatbot.model.DialogflowResponse;
import com.wintersoft.wcds.chatbot.service.FirestoreService;
import com.wintersoft.wcds.chatbot.service.SessionService;
import com.wintersoft.wcds.model.Service;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class ServiceLookupHandler implements IntentHandler {

    private static final Logger logger = LoggerFactory.getLogger(ServiceLookupHandler.class);
    private final FirestoreService firestoreService = new FirestoreService();
    private final SessionService sessionService = new SessionService();

    @Override
    public DialogflowResponse handle(DialogflowRequest request) {
        try {
            String serviceAccessCode = extractParameter(request, "serviceAccessCode");

            if (serviceAccessCode == null || serviceAccessCode.isEmpty()) {
                return DialogflowResponse.text(
                    "Please provide a valid service access code (e.g., SVC123456)."
                );
            }

            Service service = firestoreService.getService(serviceAccessCode);

            if (service == null) {
                String responseText = String.format(
                    "Sorry, I couldn't find a service with code %s. Please check the code and try again.",
                    serviceAccessCode
                );
                saveSession(request, "lookup service " + serviceAccessCode, responseText);
                return DialogflowResponse.text(responseText);
            }

            String responseText = formatServiceResponse(service);
            saveSession(request, "lookup service " + serviceAccessCode, responseText);

            return DialogflowResponse.text(responseText);

        } catch (Exception e) {
            logger.error("Error handling ServiceLookup intent", e);
            return DialogflowResponse.error(
                "Sorry, I encountered an error looking up that service. Please try again later."
            );
        }
    }

    private String formatServiceResponse(Service service) {
        StringBuilder sb = new StringBuilder("Service Details:\n\n");
        sb.append("📋 Name: ").append(service.name()).append("\n");
        sb.append("🔖 Code: ").append(service.serviceAccessCode()).append("\n");
        sb.append("📝 Description: ").append(service.description()).append("\n");
        sb.append("💰 Hourly Rate: $").append(service.hourlyRate()).append("\n");
        sb.append("✅ Availability: ").append(service.availability());

        if (service.discountCode() != null && !service.discountCode().isEmpty()) {
            sb.append("\n🎟️ Discount Code: ").append(service.discountCode());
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
            sessionID, userID, userMessage, botResponse, "ServiceLookup", userType
        );
    }

    private String extractSessionID(String sessionPath) {
        if (sessionPath == null || sessionPath.isEmpty()) return "unknown";
        String[] parts = sessionPath.split("/");
        return parts[parts.length - 1];
    }
}
