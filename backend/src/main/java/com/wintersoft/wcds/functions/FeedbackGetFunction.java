package com.wintersoft.wcds.functions;

import com.google.cloud.functions.HttpRequest;
import com.google.cloud.functions.HttpResponse;
import org.springframework.http.HttpMethod;

import java.util.Map;

public class FeedbackGetFunction extends BaseEndpointFunction {
    public FeedbackGetFunction() throws Exception {}
    @Override
    protected void handle(HttpRequest request, HttpResponse response) throws Exception {
        String serviceCode = firstQuery(request, "service_access_code");
        String url = analyticsApiUrl + "/feedback";
        if (serviceCode != null && !serviceCode.isBlank()) {
            url += "?serviceType=" + serviceCode;
        }
        proxyJson(response, httpProxy.proxy(
                HttpMethod.GET,
                url,
                null,
                null,
                "Analytics service",
                Map.of("x-api-key", apiKey)
        ));
    }
}
