package com.wintersoft.wcds.functions;

import com.google.cloud.functions.HttpRequest;
import com.google.cloud.functions.HttpResponse;

import java.util.Map;

public class ServicesDiscountCodesGetFunction extends BaseEndpointFunction {
    public ServicesDiscountCodesGetFunction() throws Exception {}
    @Override
    protected void handle(HttpRequest request, HttpResponse response) throws Exception {
        String serviceCode = extractPathSegment(request, 2);
        writeJson(response, 200, Map.of("discount_codes", firestore.listDiscountCodes(serviceCode)));
    }
}
