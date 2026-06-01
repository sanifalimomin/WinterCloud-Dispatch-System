package com.wintersoft.wcds.chatbot.handler;

import com.wintersoft.wcds.chatbot.ChatbotRequestAuth;
import com.wintersoft.wcds.chatbot.model.DialogflowRequest;
import com.wintersoft.wcds.chatbot.model.DialogflowResponse;
import com.wintersoft.wcds.chatbot.service.FirestoreService;
import com.wintersoft.wcds.chatbot.service.SessionService;
import com.wintersoft.wcds.model.Service;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class ServiceLookupHandler implements IntentHandler {
    
    private static final Logger logger = LoggerFactory.getLogger(ServiceLookupHandler.class);
    private final FirestoreService firestoreService = new FirestoreService();
    private final SessionService sessionService = new SessionService();
    private static final Pattern SERVICE_CODE_PATTERN = Pattern.compile("\\bSVC-?[A-Z0-9]{8}\\b");
    
    @Override
    public DialogflowResponse handle(DialogflowRequest request) {
        try {
            if (ChatbotRequestAuth.isGuestOrMissingUserType(request)) {
                return DialogflowResponse.error(
                        "ServiceLookup", ChatbotRequestAuth.SIGN_IN_REQUIRED_FOR_PROTECTED_INTENT, Map.of());
            }

            String serviceAccessCode = normalizeServiceAccessCode(extractParameter(request, "serviceAccessCode"));
            
            if (serviceAccessCode == null || serviceAccessCode.isEmpty()) {
                serviceAccessCode = extractServiceCode(request);
            }

            if (serviceAccessCode == null || serviceAccessCode.isEmpty()) {
                return DialogflowResponse.error("ServiceLookup",
                    "Please provide a valid service access code (e.g., SVC-1234ABCD)."
                    , Map.of()
                );
            }
            
            Service service = firestoreService.getService(serviceAccessCode);
            
            if (service == null) {
                String responseText = String.format(
                    "Sorry, I couldn't find a service with code %s. Please check the code and try again.",
                    serviceAccessCode
                );
                saveSession(request, "lookup service " + serviceAccessCode, responseText);
                return DialogflowResponse.error("ServiceLookup", responseText, Map.of(
                    "service_code", serviceAccessCode
                ));
            }
            
            String responseText = formatServiceResponse(service);
            saveSession(request, "lookup service " + serviceAccessCode, responseText);
            
            return DialogflowResponse.success("ServiceLookup", responseText, serviceData(service));
            
        } catch (Exception e) {
            logger.error("Error handling ServiceLookup intent", e);
            return DialogflowResponse.error("ServiceLookup",
                "Sorry, I encountered an error looking up that service. Please try again later.",
                Map.of()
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

    private Map<String, Object> serviceData(Service service) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("code", service.serviceAccessCode());
        data.put("name", service.name() != null ? service.name() : "");
        data.put("description", service.description() != null ? service.description() : "");
        data.put("hourly_rate", service.hourlyRate() != null ? service.hourlyRate().toString() : "");
        data.put("availability", service.availability() != null ? service.availability() : "");
        data.put("discount_code", service.discountCode() != null ? service.discountCode() : "");
        return data;
    }
    
    private String extractParameter(DialogflowRequest request, String paramName) {
        if (request.sessionInfo() != null && request.sessionInfo().parameters() != null) {
            Object value = request.sessionInfo().parameters().get(paramName);
            return value != null ? value.toString() : null;
        }
        return null;
    }

    private String extractServiceCode(DialogflowRequest request) {
        if (request == null) return null;
        String fromText = extractServiceCodeFromText(request.text());
        if (fromText != null) return fromText;

        if (request.messages() != null && !request.messages().isEmpty()) {
            StringBuilder sb = new StringBuilder();
            for (DialogflowRequest.Message m : request.messages()) {
                if (m == null || m.text() == null || m.text().text() == null) continue;
                for (String t : m.text().text()) {
                    if (t != null) sb.append(t).append(' ');
                }
            }
            return extractServiceCodeFromText(sb.toString());
        }
        return null;
    }

    private String extractServiceCodeFromText(String rawText) {
        if (rawText == null || rawText.isEmpty()) return null;
        Matcher matcher = SERVICE_CODE_PATTERN.matcher(rawText.toUpperCase());
        if (matcher.find()) {
            return normalizeServiceAccessCode(matcher.group());
        }
        return null;
    }

    private String normalizeServiceAccessCode(String value) {
        if (value == null) return null;
        String candidate = value.trim().toUpperCase().replaceAll("[^A-Z0-9-]", "");
        if (candidate.startsWith("SVC") && !candidate.startsWith("SVC-") && candidate.length() == 11) {
            candidate = "SVC-" + candidate.substring(3);
        }
        return SERVICE_CODE_PATTERN.matcher(candidate).matches() ? candidate : null;
    }
    
    private void saveSession(DialogflowRequest request, String userMessage, String botResponse) {
        String sessionID = extractSessionID(request.resolveSessionResource());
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
