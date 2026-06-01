package com.wintersoft.wcds.functions;

import com.google.cloud.functions.HttpRequest;
import com.google.cloud.functions.HttpResponse;

import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public class BookingsPostFunction extends BaseEndpointFunction {
    public BookingsPostFunction() throws Exception {}
    @Override
    protected void handle(HttpRequest request, HttpResponse response) throws Exception {
        Map<String, Object> body = readBody(request);
        String clientId = sessions.getUserId(readSessionId(request));
        String refCode = "BK-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        String serviceCode = value(body, "service_access_code");
        String operatorId = null;
        if (serviceCode != null) {
            Map<String, Object> service = firestore.getService(serviceCode);
            if (service != null && service.get("owner_ids") instanceof List<?> owners && !owners.isEmpty()) {
                operatorId = String.valueOf(owners.get(0));
            }
        }
        Map<String, Object> data = new HashMap<>(body);
        data.put("booking_reference_code", refCode);
        data.put("client_id", clientId);
        data.put("operator_id", operatorId);
        data.put("status", "PENDING");
        data.put("created_at", Instant.now().toString());
        data.put("updated_at", Instant.now().toString());
        firestore.createBooking(data);
        writeJson(response, 201, Map.of("booking_reference_code", refCode, "status", "PENDING"));
    }
}
