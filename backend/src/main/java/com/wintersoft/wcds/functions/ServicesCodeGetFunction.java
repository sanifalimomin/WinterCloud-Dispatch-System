package com.wintersoft.wcds.functions;

import com.google.cloud.functions.HttpRequest;
import com.google.cloud.functions.HttpResponse;

import java.util.Map;

public class ServicesCodeGetFunction extends BaseEndpointFunction {
    public ServicesCodeGetFunction() throws Exception {}
    @Override
    protected void handle(HttpRequest request, HttpResponse response) throws Exception {
        String code = extractPathSegment(request, 2);
        Map<String, Object> service = firestore.getService(code);
        if (service == null) writeJson(response, 404, Map.of("error", "Service not found"));
        else writeJson(response, 200, service);
    }
}
