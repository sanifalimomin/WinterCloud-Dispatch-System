package com.wintersoft.wcds.functions;

import com.google.cloud.functions.HttpRequest;
import com.google.cloud.functions.HttpResponse;

import java.util.Map;
import java.util.Objects;

public class DiscountCodesValidatePostFunction extends BaseEndpointFunction {
    public DiscountCodesValidatePostFunction() throws Exception {}
    @Override
    protected void handle(HttpRequest request, HttpResponse response) throws Exception {
        Map<String, Object> body = readBody(request);
        String code = value(body, "code");
        String serviceCode = value(body, "service_access_code");
        Map<String, Object> dc = firestore.getDiscountCode(code);
        if (dc == null) {
            writeJson(response, 200, Map.of("valid", false, "reason", "not_found"));
            return;
        }
        if (!Objects.equals(serviceCode, dc.get("service_access_code"))) {
            writeJson(response, 200, Map.of("valid", false, "reason", "wrong_service"));
            return;
        }
        writeJson(response, 200, Map.of(
                "valid", true,
                "discount_percent", dc.get("discount_percent"),
                "expires_at", dc.getOrDefault("expires_at", "")
        ));
    }
}
