package com.wintersoft.wcds.functions;

import com.google.cloud.functions.HttpRequest;
import com.google.cloud.functions.HttpResponse;

import java.time.Instant;
import java.util.HashMap;
import java.util.Map;

public class ServicesDiscountCodesPostFunction extends BaseEndpointFunction {
    public ServicesDiscountCodesPostFunction() throws Exception {}
    @Override
    protected void handle(HttpRequest request, HttpResponse response) throws Exception {
        String serviceCode = extractPathSegment(request, 2);
        Map<String, Object> data = new HashMap<>(readBody(request));
        data.put("service_access_code", serviceCode);
        data.put("uses_count", 0);
        data.put("active", true);
        data.put("created_at", Instant.now().toString());
        String dcId = value(data, "code");
        firestore.createDiscountCode(data);
        writeJson(response, 201, Map.of("discount_code_id", dcId));
    }
}
