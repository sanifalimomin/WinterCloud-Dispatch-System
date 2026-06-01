package com.wintersoft.wcds.functions;

import com.google.cloud.functions.HttpRequest;
import com.google.cloud.functions.HttpResponse;

import java.util.Map;

public class ServicesOwnersOperatorDeleteFunction extends BaseEndpointFunction {
    public ServicesOwnersOperatorDeleteFunction() throws Exception {}
    @Override
    protected void handle(HttpRequest request, HttpResponse response) throws Exception {
        String code = extractPathSegment(request, 2);
        String operatorId = extractPathSegment(request, 4);
        firestore.removeServiceOwner(code, operatorId);
        writeJson(response, 200, Map.of("status", "removed"));
    }
}
