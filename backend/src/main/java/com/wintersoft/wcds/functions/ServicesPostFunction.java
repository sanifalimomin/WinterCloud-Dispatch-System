package com.wintersoft.wcds.functions;

import com.google.cloud.functions.HttpRequest;
import com.google.cloud.functions.HttpResponse;

import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public class ServicesPostFunction extends BaseEndpointFunction {
    public ServicesPostFunction() throws Exception {}
    @Override
    protected void handle(HttpRequest request, HttpResponse response) throws Exception {
        Map<String, Object> body = readBody(request);
        String sessionId = readSessionId(request);
        String code = "SVC-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        String operatorId = sessions.getUserId(sessionId);
        Map<String, Object> data = new HashMap<>(body);
        data.put("service_access_code", code);
        data.put("status", "active");
        data.put("owner_ids", List.of(operatorId));
        data.put("created_at", Instant.now().toString());
        data.put("updated_at", Instant.now().toString());
        firestore.createService(data);
        writeJson(response, 201, Map.of("service_access_code", code));
    }
}
