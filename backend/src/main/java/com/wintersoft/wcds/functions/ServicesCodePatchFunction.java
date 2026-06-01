package com.wintersoft.wcds.functions;

import com.google.cloud.functions.HttpRequest;
import com.google.cloud.functions.HttpResponse;

import java.time.Instant;
import java.util.HashMap;
import java.util.Map;

public class ServicesCodePatchFunction extends BaseEndpointFunction {
    public ServicesCodePatchFunction() throws Exception {}
    @Override
    protected void handle(HttpRequest request, HttpResponse response) throws Exception {
        String code = extractPathSegment(request, 2);
        Map<String, Object> existing = firestore.getService(code);
        if (existing == null) {
            writeJson(response, 404, Map.of("error", "Service not found"));
            return;
        }
        Map<String, Object> updates = new HashMap<>(readBody(request));
        updates.remove("update_existing_booking_prices");
        updates.put("updated_at", Instant.now().toString());
        firestore.updateService(code, updates);
        writeJson(response, 200, Map.of("status", "updated", "affected_bookings", 0));
    }
}
