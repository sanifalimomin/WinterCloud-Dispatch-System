package com.wintersoft.wcds.functions;

import com.google.cloud.functions.HttpRequest;
import com.google.cloud.functions.HttpResponse;
import org.springframework.http.HttpMethod;

import java.util.Map;

public class CreateIssueTicketPostFunction extends BaseEndpointFunction {
    public CreateIssueTicketPostFunction() throws Exception {}
    @Override
    protected void handle(HttpRequest request, HttpResponse response) throws Exception {
        proxyJson(response, httpProxy.proxy(
                HttpMethod.POST,
                issuesCreateUrl,
                readBody(request),
                readSessionId(request),
                "Issues service",
                Map.of("x-api-key", apiKey)
        ));
    }
}
