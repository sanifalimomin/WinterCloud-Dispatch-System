package com.wintersoft.wcds.functions;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.google.auth.oauth2.GoogleCredentials;
import com.google.cloud.firestore.Firestore;
import com.google.cloud.firestore.FirestoreOptions;
import com.google.cloud.functions.HttpFunction;
import com.google.cloud.functions.HttpRequest;
import com.google.cloud.functions.HttpResponse;
import com.wintersoft.wcds.service.FirestoreService;
import com.wintersoft.wcds.service.HttpProxyService;
import com.wintersoft.wcds.service.NotificationService;
import com.wintersoft.wcds.service.SessionService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.server.ResponseStatusException;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.*;

public abstract class BaseEndpointFunction implements HttpFunction {
    protected static final ObjectMapper MAPPER = new ObjectMapper();
    protected final FirestoreService firestore;
    protected final SessionService sessions;
    protected final NotificationService notifications;
    protected final HttpProxyService httpProxy;
    protected final RestTemplate restTemplate;

    protected final String authApiUrl;
    protected final String notificationsApiUrl;
    protected final String issuesCreateUrl;
    protected final String issuesListUrl;
    protected final String issuesSendMsgUrl;
    protected final String chatbotProxyUrl;
    protected final String analyticsApiUrl;
    protected final String apiKey;

    protected BaseEndpointFunction() throws Exception {
        Firestore db = createFirestore();
        this.firestore = new FirestoreService(db);
        this.sessions = new SessionService(firestore);
        this.restTemplate = new RestTemplate();
        this.notifications = new NotificationService(restTemplate);
        this.httpProxy = new HttpProxyService(restTemplate);

        this.authApiUrl = env("AUTH_API_URL", "");
        this.notificationsApiUrl = env("NOTIFICATIONS_API_URL", "");
        this.issuesCreateUrl = env("ISSUES_CREATE_URL", "");
        this.issuesListUrl = env("ISSUES_LIST_URL", "");
        this.issuesSendMsgUrl = env("ISSUES_SEND_MSG_URL", "");
        this.chatbotProxyUrl = env("CHATBOT_PROXY_URL", "");
        this.analyticsApiUrl = env("ANALYTICS_API_URL", "");
        this.apiKey = env("WCDS_API_KEY", "changeme");
    }

    protected abstract void handle(HttpRequest request, HttpResponse response) throws Exception;

    @Override
    public void service(HttpRequest request, HttpResponse response) throws Exception {
        try {
            addCors(request, response);
            if ("OPTIONS".equalsIgnoreCase(request.getMethod())) {
                response.setStatusCode(204);
                return;
            }
            handle(request, response);
        } catch (ResponseStatusException e) {
            writeJson(response, e.getStatusCode().value(), Map.of("error", e.getReason() == null ? "Request failed" : e.getReason()));
        } catch (Exception e) {
            writeJson(response, 500, Map.of("error", e.getMessage() == null ? "Internal server error" : e.getMessage()));
        }
    }

    protected Map<String, Object> readBody(HttpRequest request) throws Exception {
        String raw = new String(request.getInputStream().readAllBytes(), StandardCharsets.UTF_8).trim();
        if (raw.isEmpty()) return new HashMap<>();
        return MAPPER.readValue(raw, new TypeReference<>() {});
    }

    protected String readSessionId(HttpRequest request) {
        Optional<String> fromHeader = request.getFirstHeader("x-session-id");
        if (fromHeader.isPresent() && !fromHeader.get().isBlank()) return fromHeader.get();
        Optional<String> cookie = request.getFirstHeader("Cookie");
        if (cookie.isEmpty()) return null;
        for (String part : cookie.get().split(";")) {
            String[] kv = part.trim().split("=", 2);
            if (kv.length == 2 && "wcds_session".equals(kv[0])) return kv[1];
        }
        return null;
    }

    protected String firstQuery(HttpRequest request, String name) {
        List<String> values = request.getQueryParameters().get(name);
        return values == null || values.isEmpty() ? null : values.get(0);
    }

    protected void writeJson(HttpResponse response, int status, Object body) throws Exception {
        response.setStatusCode(status);
        response.appendHeader("Content-Type", "application/json; charset=UTF-8");
        response.getWriter().write(MAPPER.writeValueAsString(body));
    }

    protected void proxyJson(HttpResponse response, ResponseEntity<?> proxy) throws Exception {
        Object body = proxy.getBody();
        int status = proxy.getStatusCode().value();
        if (body == null) {
            writeJson(response, status, Map.of());
            return;
        }
        if (body instanceof String s) {
            response.setStatusCode(status);
            response.appendHeader("Content-Type", "application/json; charset=UTF-8");
            response.getWriter().write(s);
            return;
        }
        writeJson(response, status, body);
    }

    protected static String value(Map<String, Object> map, String key) {
        Object val = map.get(key);
        return val == null ? null : String.valueOf(val);
    }
    protected static String extractPathSegment(HttpRequest request, int index) {
        String path = request.getPath();
        if (path == null || path.isBlank()) return "";
        String normalized = path.startsWith("/") ? path.substring(1) : path;
        String[] parts = normalized.split("/");
        return parts.length > index ? parts[index] : "";
    }

    private static Firestore createFirestore() throws Exception {
        String projectId = env("GCP_PROJECT_ID", "");
        String database = env("FIRESTORE_DATABASE", "(default)");
        String credsJson = env("GCP_CREDENTIALS_JSON", "");
        FirestoreOptions.Builder builder = FirestoreOptions.newBuilder();
        if (!projectId.isBlank()) builder.setProjectId(projectId);
        if (!database.isBlank() && !"(default)".equals(database)) builder.setDatabaseId(database);
        if (!credsJson.isBlank()) {
            builder.setCredentials(GoogleCredentials.fromStream(new ByteArrayInputStream(credsJson.getBytes(StandardCharsets.UTF_8))));
        }
        return builder.build().getService();
    }

    private static String env(String name, String fallback) {
        String value = System.getenv(name);
        return value == null || value.isBlank() ? fallback : value;
    }

    private static void addCors(HttpRequest request, HttpResponse response) {
        String origin = request.getFirstHeader("Origin").orElse("");
        if (!origin.isBlank()) {
            response.appendHeader("Access-Control-Allow-Origin", origin);
            response.appendHeader("Vary", "Origin");
            response.appendHeader("Access-Control-Allow-Credentials", "true");
        } else {
            response.appendHeader("Access-Control-Allow-Origin", "*");
        }
        response.appendHeader("Access-Control-Allow-Methods", "GET,POST,PATCH,DELETE,OPTIONS");
        response.appendHeader("Access-Control-Allow-Headers", "Content-Type,Authorization,x-session-id,x-api-key,X-Requested-With");
    }
}
