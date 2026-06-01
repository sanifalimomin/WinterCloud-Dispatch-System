package com.wintersoft.wcds.chatbot.handler;

import com.wintersoft.wcds.chatbot.model.DialogflowRequest;
import com.wintersoft.wcds.chatbot.model.DialogflowResponse;
import com.wintersoft.wcds.chatbot.service.SessionService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;
import java.util.Map;

public class NavigationHelpHandler implements IntentHandler {
    
    private static final Logger logger = LoggerFactory.getLogger(NavigationHelpHandler.class);
    private final SessionService sessionService = new SessionService();
    
    private static final Map<String, String> NAVIGATION_RESPONSES = Map.of(
        "guest", """
            Welcome to WinterCloud Dispatch System (WCDS). Here is how to find your way around:

            • Home & landing: use the app branding and top bar; guests start on the public landing page.
            • Services: open the "Services" tab to browse offerings, hourly rates, and public feedback from other users.
            • This assistant: you can use the Chatbot from the navigation (or this page) for general help, service codes, and how to sign in.
            • Bookings, issue tickets, and personal dashboards require an account — use "Log in" or "Register" in the top bar.

            As a guest you can explore services and chat here. To create bookings or submit issues tied to your account, please register or sign in.""",

        "client", """
            Signed in as a client — here is how WCDS is organized:

            • Overview: open "Overview" for your dashboard and quick links.
            • Services: the "Services" tab lists offerings, rates, and discounts; you can also ask me for a service by code (e.g. SVC-…).
            • Bookings: use "Bookings" to create and manage reservations; open a booking for details and status.
            • Issue tickets: use "Issue Tickets" or ask me about a booking (e.g. "issue with booking BK-…").
            • Feedback: after a service completes, use "Feedback" or the booking detail flow to leave feedback.

            Examples: "go to services", "check booking BK-5DA235E4", "find service SVC-296DE001".""",

        "operator", """
            Signed in as a dispatch operator — quick navigation:

            • Overview: summary and operational snapshot.
            • Services: manage the catalog, hourly rates, and discounts.
            • Bookings: monitor and update client bookings.
            • Issue tickets: triage and respond to client-reported issues.
            • Admin analytics: operator-only metrics and reporting (side navigation).

            You can also ask me to look up a booking or service by code (e.g. BK-…, SVC-…). What do you need: services, bookings, issues, or analytics?"""
    );
    
    @Override
    public DialogflowResponse handle(DialogflowRequest request) {
        try {
            String userType = "guest";
            String userID = null;
            
            if (request.sessionInfo() != null && request.sessionInfo().parameters() != null) {
                Object userTypeObj = request.sessionInfo().parameters().get("userType");
                if (userTypeObj != null) {
                    userType = userTypeObj.toString();
                }
                
                Object userIDObj = request.sessionInfo().parameters().get("userID");
                if (userIDObj != null) {
                    userID = userIDObj.toString();
                }
            }
            
            String responseText = NAVIGATION_RESPONSES.getOrDefault(
                userType.toLowerCase(), 
                NAVIGATION_RESPONSES.get("guest")
            );
            
            String sessionID = extractSessionID(request.resolveSessionResource());
            String userUtterance = (request.text() != null && !request.text().isBlank())
                    ? request.text().trim()
                    : "navigation help";
            sessionService.saveConversationTurn(
                sessionID,
                userID,
                userUtterance,
                responseText,
                "NavigationHelp",
                userType
            );
            
            return DialogflowResponse.success("NavigationHelp", responseText, Map.of(
                "user_type", userType.toLowerCase(),
                "sections", List.of("overview", "services", "bookings", "issues", "feedback", "account")
            ));
            
        } catch (Exception e) {
            logger.error("Error handling NavigationHelp intent", e);
            return DialogflowResponse.error("NavigationHelp", "Sorry, I encountered an error. Please try again.", Map.of());
        }
    }
    
    private String extractSessionID(String sessionPath) {
        if (sessionPath == null || sessionPath.isEmpty()) {
            return "unknown";
        }
        String[] parts = sessionPath.split("/");
        return parts[parts.length - 1];
    }
}
