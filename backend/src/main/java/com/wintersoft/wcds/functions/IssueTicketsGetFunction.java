package com.wintersoft.wcds.functions;

import com.google.cloud.functions.HttpRequest;
import com.google.cloud.functions.HttpResponse;
import org.springframework.http.HttpMethod;

import java.util.Map;

public class IssueTicketsGetFunction extends BaseEndpointFunction {
    public IssueTicketsGetFunction() throws Exception {}
    @Override
    protected void handle(HttpRequest request, HttpResponse response) throws Exception {
        String sessionId = readSessionId(request);
        String id = firstQuery(request, "id");
        String userId = firstQuery(request, "user_id");
        String url = id != null && !id.isBlank()
                ? issuesListUrl + "?id=" + id
                : issuesListUrl + "?user_id=" + ((userId != null && !userId.isBlank()) ? userId : sessions.getUserId(sessionId));
        proxyJson(response, httpProxy.proxy(
                HttpMethod.GET,
                url,
                null,
                sessionId,
                "Issues service",
                Map.of("x-api-key", apiKey)
        ));
    }
}
