package com.wintersoft.wcds.functions;

import com.google.cloud.functions.HttpRequest;
import com.google.cloud.functions.HttpResponse;

import java.util.Map;

public class ServicesDiscountCodesDcDeleteFunction extends BaseEndpointFunction {
    public ServicesDiscountCodesDcDeleteFunction() throws Exception {}
    @Override
    protected void handle(HttpRequest request, HttpResponse response) throws Exception {
        String dcCode = extractPathSegment(request, 5);
        firestore.deactivateDiscountCode(dcCode);
        writeJson(response, 200, Map.of("status", "deactivated"));
    }
}
