package com.wintersoft.wcds.controller;

import com.wintersoft.wcds.chatbot.service.IssueTicketService;
import com.wintersoft.wcds.service.HttpProxyService;
import com.wintersoft.wcds.service.SessionService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

/**
 * Proxies issue ticket requests to the GCP Python Cloud Functions (module 3).
 */
@RestController
public class IssuesController {

    private final HttpProxyService httpProxyService;
    private final SessionService sessions;
    private final IssueTicketService issueTicketService;

    @Value("${WCDS_ISSUES_CREATE_URL:}")
    private String createUrl;

    @Value("${WCDS_ISSUES_LIST_URL:}")
    private String listUrl;

    @Value("${WCDS_ISSUES_SEND_MSG_URL:}")
    private String sendMsgUrl;

    @Value("${APP_WCDS_API_KEY:changeme}")
    private String apiKey;

    public IssuesController(HttpProxyService httpProxyService, SessionService sessions) {
        this.httpProxyService = httpProxyService;
        this.sessions = sessions;
        this.issueTicketService = new IssueTicketService();
    }

    // ── POST /create-issue-ticket ──
    @PostMapping("/create-issue-ticket")
    public ResponseEntity<?> createIssueTicket(@RequestBody Map<String, Object> body,
                                                @CookieValue(value = "wcds_session", required = false) String sessionId) {
        return httpProxyService.proxy(
            HttpMethod.POST,
            createUrl,
            body,
            sessionId,
            "Issues service",
            Map.of("x-api-key", apiKey)
        );
    }

    // ── GET /issue-tickets ──
    // ?id=X   → returns single ticket with message history
    // ?user_id=X → returns list of tickets for that user (defaults to session user)
    @GetMapping("/issue-tickets")
    public ResponseEntity<?> getIssueTickets(@RequestParam(required = false) String id,
                                              @RequestParam(required = false) String user_id,
                                              @CookieValue(value = "wcds_session", required = false) String sessionId) {
        if (id != null && !id.isBlank()) {
            return httpProxyService.proxy(
                    HttpMethod.GET,
                    listUrl + "?id=" + id,
                    null,
                    sessionId,
                    "Issues service",
                    Map.of("x-api-key", apiKey)
            );
        }
        System.out.println("getIssueTickets called with user_id=" + user_id);
        String uid = (user_id != null && !user_id.isBlank()) ? user_id : sessions.getUserId(sessionId);
        ResponseEntity<?> hp = httpProxyService.proxy(
                HttpMethod.GET,
                listUrl + "?user_id=" + uid,
                null,
                sessionId,
                "Issues service",
                Map.of("x-api-key", apiKey)
        );
        System.out.println("getIssueTickets response: " + hp);
        return hp;
    }

    // ── POST /send-message ──
    @PostMapping("/send-message")
    public ResponseEntity<?> sendMessage(@RequestBody Map<String, Object> body,
                                          @CookieValue(value = "wcds_session", required = false) String sessionId) {
        return httpProxyService.proxy(
                HttpMethod.POST,
                sendMsgUrl,
                body,
                sessionId,
                "Issues service",
                Map.of("x-api-key", apiKey)
        );
    }
}
