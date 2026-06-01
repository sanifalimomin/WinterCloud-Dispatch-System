package com.wintersoft.wcds.chatbot;

import com.google.cloud.dialogflow.cx.v3.*;
import com.google.cloud.functions.HttpFunction;
import com.google.cloud.functions.HttpRequest;
import com.google.cloud.functions.HttpResponse;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.google.protobuf.ListValue;
import com.google.protobuf.Struct;
import com.google.protobuf.Value;
import com.wintersoft.wcds.chatbot.service.FirestoreService;
import com.wintersoft.wcds.chatbot.service.IssueTicketService;
import com.wintersoft.wcds.model.Booking;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.BufferedWriter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class ChatbotProxy implements HttpFunction {
    
    private static final Logger logger = LoggerFactory.getLogger(ChatbotProxy.class);
    private static final ObjectMapper objectMapper = new ObjectMapper();
    private static final String BOOKING_LOOKUP_INTENT = "BookingLookup";
    private static final String SERVICE_LOOKUP_INTENT = "ServiceLookup";
    private static final String SUBMIT_ISSUE_INTENT = "SubmitIssue";
    private static final String UNKNOWN_INTENT = "Unknown";
    private static final String NAVIGATION_HELP_INTENT = "NavigationHelp";
    private static final String DIALOGFLOW_FALLBACK = "I'm sorry, I didn't understand that. Could you rephrase?";
    private static final String SIGN_IN_REQUIRED_MESSAGE =
            "That needs a signed-in account. Please log in or register to look up bookings or services, or to submit an issue. "
                    + "You can still ask for navigation help or general questions without signing in.";
    private static final String NAVIGATION_HELP_FALLBACK_BODY = """
            Welcome to WinterCloud Dispatch System (WCDS). Here is how to find your way around:

            • Home & landing: use the app branding and top bar; guests start on the public landing page.
            • Services: open the "Services" tab to browse offerings, hourly rates, and public feedback from other users.
            • This assistant: you can use the Chatbot from the navigation (or this page) for general help, service codes, and how to sign in.
            • Bookings, issue tickets, and personal dashboards require an account — use "Log in" or "Register" in the top bar.

            As a guest you can explore services and chat here. To create bookings or submit issues tied to your account, please register or sign in.""";

    private static final String NAVIGATION_HELP_CLIENT_BODY = """
            Signed in as a client — here is how WCDS is organized:

            • Overview: open "Overview" for your dashboard and quick links.
            • Services: the "Services" tab lists offerings, rates, and discounts; you can also ask me for a service by code (e.g. SVC-…).
            • Bookings: use "Bookings" to create and manage reservations; open a booking for details and status.
            • Issue tickets: use "Issue Tickets" or ask me about a booking (e.g. "issue with booking BK-…").
            • Feedback: after a service completes, use "Feedback" or the booking detail flow to leave feedback.

            Examples: "go to services", "check booking BK-5DA235E4", "find service SVC-296DE001"."""; 

    private static final String NAVIGATION_HELP_OPERATOR_BODY = """
            Signed in as a dispatch operator — quick navigation:

            • Overview: summary and operational snapshot.
            • Services: manage the catalog, hourly rates, and discounts.
            • Bookings: monitor and update client bookings.
            • Issue tickets: triage and respond to client-reported issues.
            • Admin analytics: operator-only metrics and reporting (side navigation).

            You can also ask me to look up a booking or service by code (e.g. BK-…, SVC-…). What do you need: services, bookings, issues, or analytics?""";
    private static final Pattern BOOKING_REF_PATTERN = Pattern.compile("BK-?[A-Z0-9]{8}");
    private static final Pattern SERVICE_CODE_PATTERN = Pattern.compile("SVC-?[A-Z0-9]{8}");
    
    private static final String PROJECT_ID = System.getenv("GCP_PROJECT_ID");
    private static final String LOCATION = System.getenv("DIALOGFLOW_LOCATION");
    private static final String AGENT_ID = extractAgentId(System.getenv("DIALOGFLOW_AGENT_ID"));

    private static String extractAgentId(String agentId) {
        if (agentId == null) return null;
        int idx = agentId.lastIndexOf('/');
        return idx >= 0 ? agentId.substring(idx + 1) : agentId;
    }
    
    @Override
    public void service(HttpRequest request, HttpResponse response) throws Exception {
        response.appendHeader("Access-Control-Allow-Origin", "*");
        response.appendHeader("Access-Control-Allow-Methods", "POST, OPTIONS");
        response.appendHeader("Access-Control-Allow-Headers", "Content-Type");
        response.appendHeader("Access-Control-Max-Age", "3600");

        if ("OPTIONS".equalsIgnoreCase(request.getMethod())) {
            response.setStatusCode(204);
            return;
        }

        response.setContentType("application/json");

        if (PROJECT_ID == null || PROJECT_ID.isBlank()
                || LOCATION == null || LOCATION.isBlank()
                || AGENT_ID == null || AGENT_ID.isBlank()) {
            logger.error("Missing GCP_PROJECT_ID, DIALOGFLOW_LOCATION, or DIALOGFLOW_AGENT_ID");
            response.setStatusCode(503);
            response.getWriter().write("{\"error\": \"Chatbot proxy is not configured\"}");
            return;
        }

        try {
            @SuppressWarnings("unchecked")
            Map<String, Object> requestBody = objectMapper.readValue(
                request.getInputStream(),
                Map.class
            );

            String message = readBodyString(requestBody, "message");
            String sessionId = readBodyString(requestBody, "sessionId");
            boolean authenticated = parseAuthenticated(requestBody, sessionId);
            String userType = readBodyString(requestBody, "userType");
            String userID = readBodyString(requestBody, "userID");

            if (message == null || message.isBlank() || sessionId == null || sessionId.isBlank()) {
                response.setStatusCode(400);
                response.getWriter().write("{\"error\": \"Missing message or sessionId\"}");
                return;
            }
            Map<String, Object> chatbotResponse = detectIntent(message, sessionId, authenticated, userType, userID);
            
            BufferedWriter writer = response.getWriter();
            writer.write(objectMapper.writeValueAsString(chatbotResponse));
            
        } catch (Exception e) {
            logger.error("Error processing chatbot request", e);
            response.setStatusCode(500);
            response.getWriter().write("{\"status\":\"error\",\"error\":\"Internal server error\"}");
        }
    }
    
    private Map<String, Object> detectIntent(
            String text,
            String sessionId,
            boolean authenticated,
            String userType,
            String userID) throws Exception {
        logger.info(
                "ChatbotProxy detectIntent start; sessionId={}, authenticated={}, textLength={}",
                sessionId,
                authenticated,
                text != null ? text.length() : 0);
        SessionsSettings sessionsSettings = SessionsSettings.newBuilder()
            .setEndpoint(String.format("%s-dialogflow.googleapis.com:443", LOCATION))
            .build();

        try (SessionsClient sessionsClient = SessionsClient.create(sessionsSettings)) {
            SessionName session = SessionName.ofProjectLocationAgentSessionName(
                PROJECT_ID, LOCATION, AGENT_ID, sessionId
            );
            
            TextInput.Builder textInput = TextInput.newBuilder().setText(text);
            QueryInput queryInput = QueryInput.newBuilder()
                .setText(textInput)
                .setLanguageCode("en")
                .build();

            String effectiveUserType = authenticated
                    ? (userType != null && !userType.isBlank() ? userType : "guest")
                    : "guest";
            QueryParameters queryParameters = buildDialogflowSessionParameters(effectiveUserType, authenticated ? userID : null);

            DetectIntentRequest detectIntentRequest = DetectIntentRequest.newBuilder()
                .setSession(session.toString())
                .setQueryInput(queryInput)
                .setQueryParams(queryParameters)
                .build();
            
            DetectIntentResponse detectIntentResponse = sessionsClient.detectIntent(detectIntentRequest);
            QueryResult queryResult = detectIntentResponse.getQueryResult();
            String detectedIntent = queryResult.getIntent() != null ? queryResult.getIntent().getDisplayName() : null;
            logger.info("ChatbotProxy detectIntent result; sessionId={}, intent={}", sessionId, detectedIntent);

            if (!authenticated && requiresSignInIntent(detectedIntent)) {
                logger.info("Blocking intent {} for guest session {}", detectedIntent, sessionId);
                return buildSignInRequiredPayload(detectedIntent);
            }

            Map<String, Object> mergedPayloadFromWebhook = mergeAllPayloads(queryResult);
            String responseTextFromMessages = extractResponseText(queryResult);
            String responseTextFromPayload = extractResponseStringFromPayload(mergedPayloadFromWebhook);
            String responseTextFromMessagePayloads = extractResponseFromEachPayloadMessage(queryResult);

            String effectiveResponseText = firstNonBlank(
                    responseTextFromPayload,
                    responseTextFromMessagePayloads,
                    responseTextFromMessages);
            logger.info(
                    "ChatbotProxy raw extraction; sessionId={}, intent={}, mergedPayloadKeys={}, payloadMsgPreview={}, responseFromPayloadPreview={}, responseFromMessagesPreview={}",
                    sessionId,
                    detectedIntent,
                    mergedPayloadFromWebhook != null ? mergedPayloadFromWebhook.keySet() : List.of(),
                    preview(responseTextFromMessagePayloads),
                    preview(responseTextFromPayload),
                    preview(responseTextFromMessages)
            );

            String fallbackText = DIALOGFLOW_FALLBACK;
            if (effectiveResponseText == null || effectiveResponseText.isBlank()) {
                effectiveResponseText = fallbackText;
            }
            effectiveResponseText = sanitizeResponseText(effectiveResponseText);

            Map<String, Object> payload = mergedPayloadFromWebhook != null
                    ? new LinkedHashMap<>(mergedPayloadFromWebhook)
                    : new LinkedHashMap<>();
            payload.putIfAbsent("status", "ok");
            if (payload.get("response") instanceof String pr && !pr.isBlank()) {
                payload.put("response", sanitizeResponseText(pr));
            } else {
                payload.put("response", effectiveResponseText);
            }
            if (queryResult.getIntent() != null && !queryResult.getIntent().getDisplayName().isBlank()) {
                payload.putIfAbsent("intent", queryResult.getIntent().getDisplayName());
            }
            String payloadResponse = payload.get("response") instanceof String s ? s : effectiveResponseText;
            Map<String, Object> data = normalizeData(payload.get("data"), payloadResponse);
            payload.put("data", data);
            ensureBookingLookupFields(payload);
            ensureServiceLookupFields(payload);
            ensureSubmitIssueFields(payload);
            maybeEnrichBookingFromFirestore(text, payload);
            maybeEnrichServiceFromFirestore(text, payload);
            maybeEnrichSubmitIssueFromUserMessage(text, payload);
            ensureIntentResponseMessage(payload, effectiveResponseText);
            alignServiceLookupDataFromResponse(payload);

            if (NAVIGATION_HELP_INTENT.equalsIgnoreCase(detectedIntent)) {
                String navUserType = effectiveUserType == null ? "guest" : effectiveUserType.trim().toLowerCase(Locale.ROOT);
                payload.put("response", sanitizeResponseText(navigationHelpBody(navUserType)));

                @SuppressWarnings("unchecked")
                Map<String, Object> navData =
                        payload.get("data") instanceof Map<?, ?> m ? (Map<String, Object>) m : new LinkedHashMap<>();
                navData.put("user_type", navUserType);
                payload.put("data", navData);
            }
            logger.info(
                    "ChatbotProxy final payload; sessionId={}, intent={}, status={}, dataKeys={}, responsePreview={}",
                    sessionId,
                    payload.get("intent"),
                    payload.get("status"),
                    payload.get("data") instanceof Map<?, ?> m ? m.keySet() : List.of(),
                    preview(payload.get("response") instanceof String s ? s : null)
            );
            return payload;
        }
    }

    private static String navigationHelpBody(String userType) {
        return switch (userType) {
            case "client" -> NAVIGATION_HELP_CLIENT_BODY;
            case "operator" -> NAVIGATION_HELP_OPERATOR_BODY;
            case "guest" -> NAVIGATION_HELP_FALLBACK_BODY;
            default -> NAVIGATION_HELP_FALLBACK_BODY;
        };
    }

    private Map<String, Object> mergeAllPayloads(QueryResult queryResult) {
        Map<String, Object> merged = new LinkedHashMap<>();
        for (ResponseMessage responseMessage : queryResult.getResponseMessagesList()) {
            if (!responseMessage.hasPayload()) continue;
            Map<String, Object> part = structToMap(responseMessage.getPayload());
            if (!part.isEmpty()) {
                mergePayloadInto(merged, part);
            }
        }
        return merged.isEmpty() ? null : merged;
    }

    private void mergePayloadInto(Map<String, Object> target, Map<String, Object> source) {
        for (Map.Entry<String, Object> e : source.entrySet()) {
            String key = e.getKey();
            Object value = e.getValue();
            if ("data".equals(key) && value instanceof Map) {
                Map<String, Object> incoming = (Map<String, Object>) value;
                if (target.get("data") instanceof Map) {
                    Map<String, Object> existing = new LinkedHashMap<>((Map<String, Object>) target.get("data"));
                    mergeNestedDataMapsPreferCompleteStrings(existing, incoming);
                    target.put("data", existing);
                } else {
                    target.put("data", new LinkedHashMap<>(incoming));
                }
            } else if (matchesKeyIgnoreCase(key, "response")) {
                if (value instanceof String incomingStr) {
                    Object prev = target.get("response");
                    if (prev instanceof String prevStr) {
                        if (incomingStr.length() > prevStr.length()) {
                            target.put("response", value);
                        }
                    } else {
                        target.put("response", value);
                    }
                } else if (value instanceof Map<?, ?> nested) {
                    @SuppressWarnings("unchecked")
                    String extracted = extractResponseStringFromPayload((Map<String, Object>) nested);
                    if (extracted != null && !extracted.isBlank()) {
                        mergePayloadInto(target, new LinkedHashMap<>(Map.of("response", extracted)));
                    }
                } else {
                    target.put("response", value);
                }
            } else {
                target.put(key, value);
            }
        }
    }

    private static boolean matchesKeyIgnoreCase(String key, String constant) {
        return key != null && key.equalsIgnoreCase(constant);
    }

    private String extractResponseFromEachPayloadMessage(QueryResult queryResult) {
        for (ResponseMessage rm : queryResult.getResponseMessagesList()) {
            if (!rm.hasPayload()) {
                continue;
            }
            Map<String, Object> part = structToMap(rm.getPayload());
            String s = extractResponseStringFromPayload(part);
            if (s != null && !s.isBlank()) {
                return s;
            }
        }
        return null;
    }

    private static String extractResponseStringFromPayload(Map<String, Object> merged) {
        if (merged == null || merged.isEmpty()) {
            return null;
        }
        Object direct = getIgnoreCase(merged, "response");
        if (direct instanceof String s && !s.isBlank()) {
            return s;
        }
        if (direct instanceof Map<?, ?> m) {
            String nested = extractResponseStringFromPayload((Map<String, Object>) m);
            if (nested != null) {
                return nested;
            }
        }
        Object fr = getIgnoreCase(merged, "fulfillmentResponse");
        if (fr instanceof Map<?, ?> frMap) {
            Object messages = frMap.get("messages");
            if (messages instanceof List<?> list) {
                for (Object o : list) {
                    if (o instanceof Map<?, ?> msg) {
                        Object p = msg.get("payload");
                        if (p instanceof Map<?, ?> pay) {
                            String s = extractResponseStringFromPayload((Map<String, Object>) pay);
                            if (s != null) {
                                return s;
                            }
                        }
                    }
                }
            }
        }
        return null;
    }

    private static Object getIgnoreCase(Map<String, Object> map, String key) {
        if (map.containsKey(key)) {
            return map.get(key);
        }
        for (Map.Entry<String, Object> e : map.entrySet()) {
            if (e.getKey() != null && e.getKey().equalsIgnoreCase(key)) {
                return e.getValue();
            }
        }
        return null;
    }

    private void mergeNestedDataMapsPreferCompleteStrings(Map<String, Object> target, Map<String, Object> incoming) {
        for (Map.Entry<String, Object> e : incoming.entrySet()) {
            String k = e.getKey();
            Object v = e.getValue();
            if (v == null) continue;
            if (!target.containsKey(k)) {
                target.put(k, v);
                continue;
            }
            Object existingVal = target.get(k);
            if (existingVal instanceof String es && v instanceof String is) {
                if (is.isBlank()) {
                    continue;
                }
                if (es.isBlank() || is.length() > es.length()) {
                    target.put(k, v);
                }
            } else if (existingVal instanceof Map && v instanceof Map) {
                Map<String, Object> nested = new LinkedHashMap<>((Map<String, Object>) existingVal);
                mergeNestedDataMapsPreferCompleteStrings(nested, (Map<String, Object>) v);
                target.put(k, nested);
            } else {
                target.put(k, v);
            }
        }
    }

    private static String firstNonBlank(String... parts) {
        if (parts == null) {
            return null;
        }
        for (String p : parts) {
            if (p != null && !p.isBlank()) {
                return p;
            }
        }
        return null;
    }

    private void maybeEnrichBookingFromFirestore(String userMessage, Map<String, Object> payload) {
        Object intentObj = payload.get("intent");
        if (!(intentObj instanceof String intent) || !BOOKING_LOOKUP_INTENT.equalsIgnoreCase(intent)) {
            return;
        }
        String ref = extractBookingReferenceFromUserText(userMessage);
        if (ref == null) {
            String responseText = payload.get("response") instanceof String s ? s : null;
            ref = extractBookingReferenceFromUserText(responseText);
        }
        if (ref == null) {
            logger.warn("ChatbotProxy booking enrich skipped; no booking reference in user text or response");
            return;
        }
        // Always load from Firestore when the user message contains a BK ref. Dialogflow payloads
        // can be truncated in the Sessions API; Firestore is the source of truth.
        try {
            FirestoreService firestore = new FirestoreService();
            Map<String, Object> loaded = firestore.getBookingDataForChatbot(ref);
            if (loaded == null) {
                payload.put("status", "error");
                payload.put("response", "Sorry, I couldn't find a booking with reference code " + ref + ". Please check the code and try again.");
                Map<String, Object> errData = new LinkedHashMap<>();
                errData.put("reference", ref);
                payload.put("data", errData);
                logger.warn("ChatbotProxy booking enrich: not found in Firestore; reference={}", ref);
                return;
            }
            payload.put("data", loaded);
            payload.put("status", "ok");
            logger.info("ChatbotProxy booking enrich applied from Firestore; reference={}", ref);
        } catch (Exception ex) {
            logger.error("ChatbotProxy booking enrich failed", ex);
        }
    }

    private void maybeEnrichServiceFromFirestore(String userMessage, Map<String, Object> payload) {
        Object intentObj = payload.get("intent");
        if (!(intentObj instanceof String intent) || !SERVICE_LOOKUP_INTENT.equalsIgnoreCase(intent)) {
            return;
        }
        String code = extractServiceCodeFromUserText(userMessage);
        if (code == null) {
            String responseText = payload.get("response") instanceof String s ? s : null;
            code = extractServiceCodeFromUserText(responseText);
        }
        if (code == null) {
            logger.warn("ChatbotProxy service enrich skipped; no service code in user message or response");
            return;
        }

        try {
            FirestoreService firestore = new FirestoreService();
            Map<String, Object> loaded = firestore.getServiceDataForChatbot(code);
            if (loaded == null) {
                payload.put("status", "error");
                payload.put("response",
                        "Sorry, I couldn't find a service with code " + code + ". Please check the code and try again.");
                Map<String, Object> errData = new LinkedHashMap<>();
                errData.put("code", code);
                payload.put("data", errData);
                logger.warn("ChatbotProxy service enrich: not found in Firestore; code={}", code);
                return;
            }
            payload.put("data", loaded);
            payload.put("status", "ok");
            logger.info("ChatbotProxy service enrich applied from Firestore; code={}", code);
        } catch (Exception ex) {
            logger.error("ChatbotProxy service enrich failed", ex);
        }
    }

    private void maybeEnrichSubmitIssueFromUserMessage(String userMessage, Map<String, Object> payload) {
        Object intentObj = payload.get("intent");
        if (!(intentObj instanceof String intent) || !isSubmitIssueIntentName(intent)) {
            return;
        }
        Map<String, Object> data = normalizeData(payload.get("data"), payload.get("response") instanceof String s ? s : null);
        if (hasSubmitIssueTicketInData(data)) {
            logger.info("ChatbotProxy submit-issue enrich skipped; issue_ticket_id already present");
            return;
        }
        String bookingRef = extractBookingReferenceFromUserText(userMessage);
        String issueMessage = extractIssueMessageFromUserText(userMessage, bookingRef);
        if (bookingRef == null || issueMessage == null || issueMessage.isBlank()) {
            logger.warn("ChatbotProxy submit-issue enrich skipped; need booking ref and issue text in message");
            payload.put("status", "error");
            payload.put("response",
                    "Please provide both a booking reference code (e.g., BK-5DA235E4) and your issue message.");
            Map<String, Object> err = new LinkedHashMap<>();
            err.put("booking_reference", bookingRef != null ? bookingRef : "");
            err.put("issue_message", issueMessage != null ? issueMessage : "");
            payload.put("data", err);
            return;
        }
        try {
            FirestoreService firestore = new FirestoreService();
            Booking booking = firestore.getBooking(bookingRef);
            if (booking == null) {
                payload.put("status", "error");
                payload.put("response",
                        "Sorry, I couldn't find a booking with reference code " + bookingRef
                                + ". Please verify the code and try again.");
                Map<String, Object> err = new LinkedHashMap<>();
                err.put("booking_reference", bookingRef);
                payload.put("data", err);
                logger.warn("ChatbotProxy submit-issue enrich: booking not found; ref={}", bookingRef);
                return;
            }
            String issueTicketId = new IssueTicketService().createIssueTicket(bookingRef, issueMessage);
            Map<String, Object> success = new LinkedHashMap<>();
            success.put("issue_ticket_id", issueTicketId);
            success.put("booking_reference", bookingRef);
            success.put("status", "submitted");
            success.put("issue_message", issueMessage);
            payload.put("data", success);
            payload.put("status", "ok");
            payload.put("response", formatSubmitIssueSuccessResponse(issueTicketId, bookingRef));
            logger.info("ChatbotProxy submit-issue enrich published; ticketId={}, ref={}", issueTicketId, bookingRef);
        } catch (Exception ex) {
            logger.error("ChatbotProxy submit-issue enrich failed", ex);
            payload.put("status", "error");
            payload.put("response",
                    "Sorry, I couldn't submit your issue right now. Please try again in a moment.");
            Map<String, Object> err = new LinkedHashMap<>();
            err.put("booking_reference", bookingRef);
            err.put("issue_message", issueMessage);
            payload.put("data", err);
        }
    }

    private static boolean isSubmitIssueIntentName(String intent) {
        if (intent == null || intent.isBlank()) return false;
        String normalized = intent.trim();
        return SUBMIT_ISSUE_INTENT.equalsIgnoreCase(normalized)
                || "SubmitConcern".equalsIgnoreCase(normalized);
    }

    private static boolean hasSubmitIssueTicketInData(Map<String, Object> data) {
        return data != null && !dataValueStatic(data, "issue_ticket_id").isBlank();
    }

    private static String dataValueStatic(Map<String, Object> data, String key) {
        Object value = data.get(key);
        if (value == null) return "";
        return String.valueOf(value).trim();
    }

    private String extractIssueMessageFromUserText(String full, String bookingRef) {
        if (full == null || bookingRef == null) return null;
        String after = extractTextAfterBookingRef(full, bookingRef);
        if (after != null && !after.isBlank()) {
            return after;
        }
        return extractTextBeforeBookingRef(full, bookingRef);
    }

    private String extractTextAfterBookingRef(String full, String bookingRef) {
        Matcher m = Pattern.compile(Pattern.quote(bookingRef), Pattern.CASE_INSENSITIVE).matcher(full);
        if (!m.find()) return null;
        String tail = full.substring(m.end()).trim();
        tail = tail.replaceFirst("^[\\s:;,.\\-–—]+", "").trim();
        return tail.isBlank() ? null : tail;
    }

    private String extractTextBeforeBookingRef(String full, String bookingRef) {
        Matcher m = Pattern.compile(Pattern.quote(bookingRef), Pattern.CASE_INSENSITIVE).matcher(full);
        if (!m.find()) return null;
        String head = full.substring(0, m.start()).trim();
        head = head.replaceFirst("[\\s:;,.\\-–—]+$", "").trim();
        return head.isBlank() ? null : head;
    }

    private String formatSubmitIssueSuccessResponse(String issueTicketId, String bookingRef) {
        return """
                Your issue has been submitted successfully!

                🎫 Issue Ticket ID: %s
                📋 Booking Reference: %s

                A dispatch operator will be assigned to your issue shortly and will contact you.
                You can check the status of your issue in your account dashboard."""
                .formatted(issueTicketId, bookingRef)
                .trim();
    }

    private String extractBookingReferenceFromUserText(String rawText) {
        if (rawText == null || rawText.isBlank()) return null;
        Matcher matcher = BOOKING_REF_PATTERN.matcher(rawText.toUpperCase());
        if (!matcher.find()) return null;
        return normalizeBookingReference(matcher.group());
    }

    private String normalizeBookingReference(String value) {
        if (value == null) return null;
        String candidate = value.trim().toUpperCase().replaceAll("[^A-Z0-9-]", "");
        if (candidate.isEmpty()) return null;
        if (candidate.startsWith("BK") && !candidate.startsWith("BK-") && candidate.length() == 10) {
            candidate = "BK-" + candidate.substring(2);
        }
        Matcher m = BOOKING_REF_PATTERN.matcher(candidate);
        return m.matches() ? candidate : null;
    }

    private String extractServiceCodeFromUserText(String rawText) {
        if (rawText == null || rawText.isBlank()) return null;
        Matcher matcher = SERVICE_CODE_PATTERN.matcher(rawText.toUpperCase());
        if (!matcher.find()) return null;
        return normalizeServiceAccessCode(matcher.group());
    }

    private String normalizeServiceAccessCode(String value) {
        if (value == null) return null;
        String candidate = value.trim().toUpperCase().replaceAll("[^A-Z0-9-]", "");
        if (candidate.isEmpty()) return null;
        if (candidate.startsWith("SVC") && !candidate.startsWith("SVC-") && candidate.length() == 11) {
            candidate = "SVC-" + candidate.substring(3);
        }
        Matcher m = SERVICE_CODE_PATTERN.matcher(candidate);
        return m.matches() ? candidate : null;
    }

    private String extractResponseText(QueryResult queryResult) {
        List<String> parts = new ArrayList<>();
        for (ResponseMessage responseMessage : queryResult.getResponseMessagesList()) {
            if (responseMessage.hasText()) {
                for (String t : responseMessage.getText().getTextList()) {
                    if (t != null && !t.isBlank()) {
                        parts.add(t.trim());
                    }
                }
            }
        }
        if (parts.isEmpty()) return null;
        return String.join("\n", parts);
    }

    private String sanitizeResponseText(String input) {
        if (input == null || input.isEmpty()) return input;
        StringBuilder out = new StringBuilder(input.length());
        for (int i = 0; i < input.length(); i++) {
            char c = input.charAt(i);
            if (Character.isHighSurrogate(c)) {
                if (i + 1 < input.length() && Character.isLowSurrogate(input.charAt(i + 1))) {
                    out.append(c).append(input.charAt(i + 1));
                    i++;
                } else {
                    out.append('?');
                }
            } else if (Character.isLowSurrogate(c)) {
                out.append('?');
            } else {
                out.append(c);
            }
        }
        return out.toString();
    }

    private Map<String, String> extractKeyValueData(String text) {
        Map<String, String> data = new LinkedHashMap<>();
        if (text == null || text.isBlank()) return data;
        String[] lines = text.split("\\R");
        for (String line : lines) {
            if (line == null) continue;
            String clean = line.trim();
            if (clean.isEmpty()) continue;

            int idx = clean.indexOf(':');
            if (idx <= 0 || idx >= clean.length() - 1) continue;

            String key = clean.substring(0, idx).trim()
                    .replaceAll("^[^A-Za-z0-9]+", "")
                    .replaceAll("\\s+", "_")
                    .toLowerCase();
            String value = clean.substring(idx + 1).trim();
            if (!key.isEmpty() && !value.isEmpty()) {
                data.put(key, value);
            }
        }
        return data;
    }

    private Map<String, Object> normalizeData(Object rawData, String responseText) {
        Map<String, Object> normalized = new LinkedHashMap<>();
        if (rawData instanceof Map<?, ?> dataMap) {
            dataMap.forEach((key, value) -> {
                if (key instanceof String k) {
                    String canonicalKey = canonicalDataKey(toSnakeCase(k));
                    normalized.put(canonicalKey, value);
                }
            });
            if (!normalized.isEmpty()) return normalized;
        }
        Map<String, String> extracted = extractKeyValueData(responseText);
        extracted.forEach((key, value) -> normalized.put(canonicalDataKey(key), value));
        return normalized;
    }

    private void ensureBookingLookupFields(Map<String, Object> payload) {
        Object intentObj = payload.get("intent");
        if (!(intentObj instanceof String intent) || !BOOKING_LOOKUP_INTENT.equalsIgnoreCase(intent)) {
            return;
        }
        Map<String, Object> data = normalizeData(payload.get("data"), payload.get("response") instanceof String s ? s : null);
        data.putIfAbsent("reference", "");
        data.putIfAbsent("service_code", "");
        data.putIfAbsent("date", "");
        data.putIfAbsent("time", "");
        data.putIfAbsent("status", "");
        data.putIfAbsent("operator", "");
        data.putIfAbsent("booked_on", "");
        payload.put("data", data);
        logger.info("ChatbotProxy booking normalization; data={}", data);
    }

    private void ensureServiceLookupFields(Map<String, Object> payload) {
        Object intentObj = payload.get("intent");
        if (!(intentObj instanceof String intent) || !SERVICE_LOOKUP_INTENT.equalsIgnoreCase(intent)) {
            return;
        }
        Map<String, Object> data = normalizeData(payload.get("data"), payload.get("response") instanceof String s ? s : null);
        if ((data.get("code") == null || dataValue(data, "code").isBlank()) && !dataValue(data, "service_code").isBlank()) {
            data.put("code", dataValue(data, "service_code"));
        }
        data.putIfAbsent("code", "");
        data.putIfAbsent("name", "");
        data.putIfAbsent("description", "");
        data.putIfAbsent("hourly_rate", "");
        data.putIfAbsent("availability", "");
        data.putIfAbsent("discount_code", "");
        payload.put("data", data);
    }

    private void ensureSubmitIssueFields(Map<String, Object> payload) {
        if (!isSubmitIssueIntentName(String.valueOf(payload.get("intent")))) {
            return;
        }
        Map<String, Object> data = normalizeData(payload.get("data"), payload.get("response") instanceof String s ? s : null);
        data.putIfAbsent("issue_ticket_id", "");
        data.putIfAbsent("booking_reference", "");
        data.putIfAbsent("status", "");
        data.putIfAbsent("issue_message", "");
        payload.put("data", data);
    }

    private void ensureIntentResponseMessage(Map<String, Object> payload, String responseText) {
        if ("error".equals(String.valueOf(payload.get("status")))) {
            return;
        }
        String intent = payload.get("intent") instanceof String i && !i.isBlank() ? i : UNKNOWN_INTENT;
        String currentResponse = payload.get("response") instanceof String r ? r : responseText;
        Map<String, Object> data = normalizeData(payload.get("data"), currentResponse);
        String candidate = payload.get("response") instanceof String r ? r.trim() : "";

        if (BOOKING_LOOKUP_INTENT.equalsIgnoreCase(intent)) {
            if (hasAnyBookingValue(data)) {
                String formatted = formatBookingLookupResponse(data);
                payload.put("response", formatted);
                payload.put("data", data);
                return;
            }
        }

        if (SERVICE_LOOKUP_INTENT.equalsIgnoreCase(intent)) {
            if (hasAnyServiceValue(data)) {
                String formatted = formatServiceLookupResponse(data);
                payload.put("response", formatted);
                payload.put("data", data);
                return;
            }
        }

        if (isSubmitIssueIntentName(intent)) {
            if (hasSubmitIssueTicketInData(data)) {
                String ticketId = dataValue(data, "issue_ticket_id");
                String bookingRef = dataValue(data, "booking_reference");
                if (bookingRef.isBlank()) {
                    bookingRef = dataValue(data, "booking_reference_code");
                }
                payload.put("response", formatSubmitIssueSuccessResponse(ticketId, bookingRef));
                payload.put("data", data);
                return;
            }
        }

        if (!candidate.isBlank()) {
            payload.put("response", sanitizeResponseText(candidate));
            return;
        }

        if (responseText != null && !responseText.isBlank()) {
            payload.put("response", sanitizeResponseText(responseText));
            payload.put("data", data);
            return;
        }

        payload.put("response", "Request processed for intent: " + intent + ".");
        payload.put("data", data);
    }

    private void alignServiceLookupDataFromResponse(Map<String, Object> payload) {
        if (!SERVICE_LOOKUP_INTENT.equalsIgnoreCase(String.valueOf(payload.get("intent")))) {
            return;
        }
        Object respObj = payload.get("response");
        if (!(respObj instanceof String text) || text.isBlank()) {
            return;
        }
        if (!text.contains("Service Details")) {
            return;
        }
        Map<String, String> parsed = parseServiceDetailLinesFromResponse(text);
        if (parsed.isEmpty()) {
            return;
        }
        @SuppressWarnings("unchecked")
        Map<String, Object> data = payload.get("data") instanceof Map<?, ?> m
                ? new LinkedHashMap<>((Map<String, Object>) m)
                : new LinkedHashMap<>();
        for (Map.Entry<String, String> e : parsed.entrySet()) {
            String k = e.getKey();
            String v = e.getValue();
            if (v == null || v.isBlank()) {
                continue;
            }
            Object prev = data.get(k);
            if (!(prev instanceof String ps) || v.length() >= ps.length()) {
                data.put(k, v);
            }
        }
        payload.put("data", data);
    }

    private Map<String, String> parseServiceDetailLinesFromResponse(String text) {
        Map<String, String> out = new LinkedHashMap<>();
        for (String rawLine : text.split("\\R")) {
            String line = rawLine.trim();
            if (line.isEmpty()) {
                continue;
            }
            int colon = line.indexOf(':');
            if (colon <= 0 || colon >= line.length() - 1) {
                continue;
            }
            String label = line.substring(0, colon).trim();
            String value = line.substring(colon + 1).trim();
            String norm = label.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", " ").trim();
            String key = mapServiceDetailLabelToKey(norm);
            if (key == null) {
                continue;
            }
            if ("hourly_rate".equals(key)) {
                value = value.replaceFirst("^\\$\\s*", "").trim();
            }
            out.put(key, value);
        }
        return out;
    }

    private String mapServiceDetailLabelToKey(String norm) {
        if (norm.contains("hourly") && norm.contains("rate")) {
            return "hourly_rate";
        }
        if (norm.contains("availability")) {
            return "availability";
        }
        if (norm.contains("description")) {
            return "description";
        }
        if (norm.contains("discount")) {
            return "discount_code";
        }
        if (norm.contains("service") && norm.contains("code")) {
            return "code";
        }
        if (norm.equals("code") || norm.endsWith(" code")) {
            return "code";
        }
        if (norm.equals("name") || (norm.contains("name") && !norm.contains("service"))) {
            return "name";
        }
        return null;
    }

    private String formatBookingLookupResponse(Map<String, Object> data) {
        String reference = dataValue(data, "reference");
        String serviceCode = dataValue(data, "service_code");
        String date = dataValue(data, "date");
        String time = dataValue(data, "time");
        String status = dataValue(data, "status");
        String operator = dataValue(data, "operator");
        String bookedOn = dataValue(data, "booked_on");

        return """
                Booking Details:

                Reference: %s
                Service Code: %s
                Date: %s
                Time: %s
                Status: %s
                Operator: %s
                Booked On: %s
                """.formatted(
                emptyAsPlaceholder(reference),
                emptyAsPlaceholder(serviceCode),
                emptyAsPlaceholder(date),
                emptyAsPlaceholder(time),
                emptyAsPlaceholder(status),
                emptyAsPlaceholder(operator),
                emptyAsPlaceholder(bookedOn)
        ).trim();
    }

    private String formatServiceLookupResponse(Map<String, Object> data) {
        String name = dataValue(data, "name");
        String code = dataValue(data, "code");
        if (code.isBlank()) {
            code = dataValue(data, "service_code");
        }
        String description = dataValue(data, "description");
        String hourlyRate = dataValue(data, "hourly_rate");
        String availability = dataValue(data, "availability");
        String discount = dataValue(data, "discount_code");

        StringBuilder sb = new StringBuilder("Service Details:\n\n");
        sb.append("📋 Name: ").append(emptyAsPlaceholder(name)).append("\n");
        sb.append("🔖 Code: ").append(emptyAsPlaceholder(code)).append("\n");
        sb.append("📝 Description: ").append(emptyAsPlaceholder(description)).append("\n");
        sb.append("💰 Hourly Rate: $").append(emptyAsPlaceholder(hourlyRate)).append("\n");
        sb.append("✅ Availability: ").append(emptyAsPlaceholder(availability));
        if (!discount.isBlank()) {
            sb.append("\n🎟️ Discount Code: ").append(discount);
        }
        return sb.toString();
    }

    private String dataValue(Map<String, Object> data, String key) {
        Object value = data.get(key);
        if (value == null) return "";
        return String.valueOf(value).trim();
    }

    private String emptyAsPlaceholder(String value) {
        return value == null || value.isBlank() ? "Not available" : value;
    }

    private String preview(String text) {
        if (text == null) return "<null>";
        String normalized = text.replace('\n', ' ').trim();
        if (normalized.length() <= 160) return normalized;
        return normalized.substring(0, 160) + "...";
    }

    private boolean hasAnyBookingValue(Map<String, Object> data) {
        return !dataValue(data, "reference").isBlank()
                || !dataValue(data, "service_code").isBlank()
                || !dataValue(data, "date").isBlank()
                || !dataValue(data, "time").isBlank()
                || !dataValue(data, "status").isBlank()
                || !dataValue(data, "operator").isBlank()
                || !dataValue(data, "booked_on").isBlank();
    }

    private boolean hasAnyServiceValue(Map<String, Object> data) {
        return !dataValue(data, "code").isBlank()
                || !dataValue(data, "name").isBlank()
                || !dataValue(data, "description").isBlank()
                || !dataValue(data, "hourly_rate").isBlank()
                || !dataValue(data, "availability").isBlank()
                || !dataValue(data, "discount_code").isBlank();
    }

    private String toSnakeCase(String rawKey) {
        if (rawKey == null || rawKey.isBlank()) return "";
        String withUnderscores = rawKey
                .replaceAll("([a-z0-9])([A-Z])", "$1_$2")
                .replaceAll("[\\s\\-]+", "_")
                .toLowerCase();
        return withUnderscores.replaceAll("[^a-z0-9_]", "");
    }

    private String canonicalDataKey(String key) {
        return switch (key) {
            case "booking_reference", "booking_reference_code", "reference_code" -> "reference";
            case "service_access_code" -> "service_code";
            case "operator_id" -> "operator";
            case "created_at", "booked_at" -> "booked_on";
            case "hourlyrate", "hourly_rate_usd" -> "hourly_rate";
            default -> key;
        };
    }

    private static String readBodyString(Map<String, Object> body, String key) {
        if (body == null) {
            return null;
        }
        Object o = body.get(key);
        if (o == null) {
            return null;
        }
        String s = o.toString().trim();
        return s.isEmpty() ? null : s;
    }

    private static boolean parseAuthenticated(Map<String, Object> body, String sessionId) {
        if (body != null && body.containsKey("authenticated")) {
            Object v = body.get("authenticated");
            if (v instanceof Boolean b) {
                return b;
            }
            if (v instanceof String s) {
                return "true".equalsIgnoreCase(s.trim());
            }
        }
        return sessionId != null && !"wcds-guest".equals(sessionId);
    }

    private static QueryParameters buildDialogflowSessionParameters(String userType, String userID) {
        String ut = userType != null && !userType.isBlank() ? userType.trim().toLowerCase(Locale.ROOT) : "guest";
        Struct.Builder params = Struct.newBuilder();
        params.putFields("userType", Value.newBuilder().setStringValue(ut).build());
        if (userID != null && !userID.isBlank()) {
            params.putFields("userID", Value.newBuilder().setStringValue(userID.trim()).build());
        }
        return QueryParameters.newBuilder().setParameters(params.build()).build();
    }

    private static boolean requiresSignInIntent(String intentDisplayName) {
        if (intentDisplayName == null || intentDisplayName.isBlank()) {
            return false;
        }
        String n = intentDisplayName.trim();
        return BOOKING_LOOKUP_INTENT.equals(n)
                || SERVICE_LOOKUP_INTENT.equals(n)
                || SUBMIT_ISSUE_INTENT.equals(n);
    }

    private static Map<String, Object> buildSignInRequiredPayload(String intentDisplayName) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("status", "error");
        payload.put(
                "intent",
                intentDisplayName != null && !intentDisplayName.isBlank() ? intentDisplayName : UNKNOWN_INTENT);
        payload.put("response", SIGN_IN_REQUIRED_MESSAGE);
        payload.put("data", Map.of());
        return payload;
    }

    private Map<String, Object> structToMap(Struct struct) {
        Map<String, Object> map = new LinkedHashMap<>();
        for (Map.Entry<String, Value> entry : struct.getFieldsMap().entrySet()) {
            map.put(entry.getKey(), valueToJava(entry.getValue()));
        }
        return map;
    }

    private Object valueToJava(Value value) {
        return switch (value.getKindCase()) {
            case STRING_VALUE -> value.getStringValue();
            case NUMBER_VALUE -> value.getNumberValue();
            case BOOL_VALUE -> value.getBoolValue();
            case STRUCT_VALUE -> structToMap(value.getStructValue());
            case LIST_VALUE -> listToJava(value.getListValue());
            case NULL_VALUE, KIND_NOT_SET -> null;
        };
    }

    private List<Object> listToJava(ListValue listValue) {
        List<Object> list = new ArrayList<>();
        for (Value value : listValue.getValuesList()) {
            list.add(valueToJava(value));
        }
        return list;
    }
}
