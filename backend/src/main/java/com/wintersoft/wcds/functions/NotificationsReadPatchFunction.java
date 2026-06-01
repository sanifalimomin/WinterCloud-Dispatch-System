package com.wintersoft.wcds.functions;

import com.google.cloud.functions.HttpRequest;
import com.google.cloud.functions.HttpResponse;
import org.springframework.http.HttpMethod;

import java.util.Map;

public class NotificationsReadPatchFunction extends BaseEndpointFunction {
    public NotificationsReadPatchFunction() throws Exception {}
    @Override
    protected void handle(HttpRequest request, HttpResponse response) throws Exception {
        String id = extractPathSegment(request, 2);
        String userId = sessions.getUserId(readSessionId(request));
        proxyJson(response, httpProxy.proxy(
                HttpMethod.PATCH,
                notificationsApiUrl + "/notifications/" + id + "/read?user_id=" + userId,
                null,
                null,
                "Notifications service",
                Map.of("x-api-key", apiKey)
        ));
    }
}
