package com.wintersoft.wcds.functions;

import com.google.cloud.functions.HttpRequest;
import com.google.cloud.functions.HttpResponse;

import java.util.Map;

public class ServicesOwnersPostFunction extends BaseEndpointFunction {
    public ServicesOwnersPostFunction() throws Exception {}
    @Override
    protected void handle(HttpRequest request, HttpResponse response) throws Exception {
        String code = extractPathSegment(request, 2);
        firestore.addServiceOwner(code, value(readBody(request), "operator_id"));
        writeJson(response, 200, Map.of("status", "added"));
    }
}
