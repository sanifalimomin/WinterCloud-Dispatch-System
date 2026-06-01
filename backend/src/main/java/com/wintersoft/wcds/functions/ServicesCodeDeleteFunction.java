package com.wintersoft.wcds.functions;

import com.google.cloud.functions.HttpRequest;
import com.google.cloud.functions.HttpResponse;

import java.util.Map;

public class ServicesCodeDeleteFunction extends BaseEndpointFunction {
    public ServicesCodeDeleteFunction() throws Exception {}
    @Override
    protected void handle(HttpRequest request, HttpResponse response) throws Exception {
        String code = extractPathSegment(request, 2);
        Map<String, Object> existing = firestore.getService(code);
        if (existing == null) {
            writeJson(response, 404, Map.of("error", "Service not found"));
            return;
        }
        firestore.deleteService(code);
        writeJson(response, 200, Map.of("status", "deleted", "active_bookings", 0));
    }
}
