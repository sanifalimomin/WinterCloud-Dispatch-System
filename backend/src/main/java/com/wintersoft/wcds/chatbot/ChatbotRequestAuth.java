package com.wintersoft.wcds.chatbot;

import com.wintersoft.wcds.chatbot.model.DialogflowRequest;

public final class ChatbotRequestAuth {

    public static final String SIGN_IN_REQUIRED_FOR_PROTECTED_INTENT =
            "That needs a signed-in account. Please log in or register to use this feature.";

    private ChatbotRequestAuth() {}

    public static boolean isGuestOrMissingUserType(DialogflowRequest request) {
        String ut = readUserType(request);
        return ut == null || ut.isBlank() || "guest".equalsIgnoreCase(ut.trim());
    }

    public static String readUserType(DialogflowRequest request) {
        if (request.sessionInfo() == null || request.sessionInfo().parameters() == null) {
            return null;
        }
        Object o = request.sessionInfo().parameters().get("userType");
        return o != null ? o.toString().trim() : null;
    }
}
