package com.wintersoft.wcds.functions;

import com.google.cloud.functions.HttpRequest;
import com.google.cloud.functions.HttpResponse;
import org.springframework.http.HttpMethod;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class StatsGetFunction extends BaseEndpointFunction {
    public StatsGetFunction() throws Exception {}

    @Override
    protected void handle(HttpRequest request, HttpResponse response) throws Exception {
        String sessionId = readSessionId(request);
        Map<String, Object> sessionData = sessions.validate(sessionId);
        String userId = String.valueOf(sessionData.get("user_id"));
        String role = String.valueOf(sessionData.get("role"));

        List<Map<String, Object>> allBookings = firestore.listBookings(role, userId, null, null);
        int totalBookings = allBookings.size();
        int openBookings = 0;
        int totalCompleted = 0;
        int totalNotCompleted = 0;
        for (Map<String, Object> booking : allBookings) {
            String status = value(booking, "status");
            if (status == null) continue;
            switch (status) {
                case "PENDING", "ACCEPTED", "IN_PROGRESS" -> openBookings++;
                case "COMPLETED" -> totalCompleted++;
                case "REJECTED", "CANCELLED", "UNABLE_TO_COMPLETE" -> totalNotCompleted++;
                default -> {
                }
            }
        }

        int totalIssues = firestore.countIssueTickets(userId);

        Map<String, Object> analyticsSummary = new HashMap<>();
        String analyticsError = null;
        Integer analyticsStatus = null;
        try {
            var analyticsRes = httpProxy.proxy(
                    HttpMethod.GET,
                    analyticsApiUrl + "/statistics",
                    null,
                    null,
                    "Analytics service",
                    Map.of("x-api-key", apiKey)
            );
            analyticsStatus = analyticsRes.getStatusCodeValue();

            if (!analyticsRes.getStatusCode().is2xxSuccessful()) {
                analyticsError = "Analytics API returned HTTP " + analyticsStatus;
                if (analyticsRes.getBody() instanceof Map<?, ?> m && m.get("error") != null) {
                    analyticsError = analyticsError + ": " + String.valueOf(m.get("error"));
                }
            } else {
                Object body = analyticsRes.getBody();
                if (body instanceof String raw && raw != null && !raw.isBlank()) {
                    analyticsSummary = MAPPER.readValue(raw, Map.class);
                } else if (body instanceof Map<?, ?> mapBody) {
                    @SuppressWarnings("unchecked")
                    Map<String, Object> casted = (Map<String, Object>) mapBody;
                    analyticsSummary = casted;
                } else {
                    analyticsError = "Analytics API returned an unexpected response body";
                }
            }
        } catch (Exception ignored) {
            analyticsError = "Analytics API call failed";
        }

        @SuppressWarnings("unchecked")
        Map<String, Object> feedbackStats = analyticsSummary.get("feedback") instanceof Map<?, ?> f ? (Map<String, Object>) f : Map.of();
        Number avgRatingNum = feedbackStats.get("averageRating") instanceof Number n ? n : null;
        Double avgRating = avgRatingNum == null ? null : Math.round(avgRatingNum.doubleValue() * 10.0) / 10.0;

        @SuppressWarnings("unchecked")
        Map<String, Object> sentimentCounts = feedbackStats.get("sentiments") instanceof Map<?, ?> s ? (Map<String, Object>) s : Map.of();
        int pos = sentimentCounts.get("POSITIVE") instanceof Number n ? n.intValue() : 0;
        int neg = sentimentCounts.get("NEGATIVE") instanceof Number n ? n.intValue() : 0;
        int neu = sentimentCounts.get("NEUTRAL") instanceof Number n ? n.intValue() : 0;
        int mix = sentimentCounts.get("MIXED") instanceof Number n ? n.intValue() : 0;
        String sentiment;
        if (pos + neg + neu + mix == 0 && avgRating == null) {
            sentiment = null;
        } else if (pos + neg + neu + mix == 0) {
            sentiment = "NEUTRAL";
        } else {
            sentiment = pos > neg ? "POSITIVE" : (neg > pos ? "NEGATIVE" : "NEUTRAL");
        }

        int feedbackCount = feedbackStats.get("count") instanceof Number n ? n.intValue() : 0;

        Map<String, Object> usersAnalytics = new HashMap<>();
        if (analyticsSummary.get("users") instanceof Map<?, ?> u) {
            @SuppressWarnings("unchecked")
            Map<String, Object> um = (Map<String, Object>) u;
            if (um.get("trackedUsers") instanceof Number n) usersAnalytics.put("tracked_users", n.intValue());
            if (um.get("totalLogins") instanceof Number n) usersAnalytics.put("total_logins", n.intValue());
            if (um.get("activeUsersLast7Days") instanceof Number n) usersAnalytics.put("active_users_last_7_days", n.intValue());
        }

        Map<String, Object> output = new HashMap<>();
        output.put("total_bookings", totalBookings);
        output.put("open_bookings", openBookings);
        output.put("total_completed", totalCompleted);
        output.put("total_not_completed", totalNotCompleted);
        output.put("avg_completion_minutes", 60.0);
        output.put("total_issues", totalIssues);
        output.put("avg_rating", avgRating);
        output.put("sentiment", sentiment);
        output.put("feedback_count", feedbackCount);
        if (feedbackCount > 0 || pos + neg + neu + mix > 0) {
            output.put("sentiment_breakdown", Map.of(
                    "POSITIVE", pos,
                    "NEGATIVE", neg,
                    "NEUTRAL", neu,
                    "MIXED", mix
            ));
        }
        if (analyticsError != null) {
            output.put("analytics_error", analyticsError);
        }
        if (analyticsStatus != null) {
            output.put("analytics_status", analyticsStatus);
        }
        if (!usersAnalytics.isEmpty()) {
            output.put("analytics_users", usersAnalytics);
        }
        writeJson(response, 200, output);
    }
}
