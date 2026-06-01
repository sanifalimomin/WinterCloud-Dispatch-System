package com.wintersoft.wcds.functions;

import com.google.cloud.functions.HttpRequest;
import com.google.cloud.functions.HttpResponse;
import org.springframework.http.HttpMethod;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class FeedbackPostFunction extends BaseEndpointFunction {
    public FeedbackPostFunction() throws Exception {}
    @Override
    protected void handle(HttpRequest request, HttpResponse response) throws Exception {
        String sessionId = readSessionId(request);
        Map<String, Object> session = sessions.validate(sessionId);
        String clientId = String.valueOf(session.get("user_id"));
        String userEmail = String.valueOf(session.getOrDefault("email", ""));

        Map<String, Object> body = new HashMap<>(readBody(request));
        String bookingCode = value(body, "booking_reference_code");
        Map<String, Object> booking = bookingCode == null ? null : firestore.getBooking(bookingCode);

        String serviceType = booking == null
                ? "UNKNOWN"
                : String.valueOf(booking.getOrDefault("service_access_code", "UNKNOWN"));
        String operatorId = booking == null ? null : value(booking, "operator_id");
        String workerId = null;
        if (booking != null && booking.get("worker_ids") instanceof List<?> workerIds && !workerIds.isEmpty()) {
            workerId = String.valueOf(workerIds.get(0));
        }

        Map<String, Object> analyticsPayload = new HashMap<>();
        analyticsPayload.put("userId", clientId);
        analyticsPayload.put("userEmail", userEmail);
        analyticsPayload.put("bookingReferenceCode", bookingCode);
        analyticsPayload.put("serviceType", serviceType);
        analyticsPayload.put("rating", body.getOrDefault("rating", 3));
        analyticsPayload.put("comment", body.getOrDefault("comment", ""));
        analyticsPayload.put("operatorId", operatorId);
        analyticsPayload.put("workerId", workerId);

        proxyJson(response, httpProxy.proxy(
                HttpMethod.POST,
                analyticsApiUrl + "/feedback",
                analyticsPayload,
                null,
                "Analytics service",
                Map.of("x-api-key", apiKey)
        ));
    }
}
