package com.wintersoft.wcds.functions;

import com.google.cloud.functions.HttpRequest;
import com.google.cloud.functions.HttpResponse;
import org.springframework.http.HttpMethod;

public class UsersPatchFunction extends BaseEndpointFunction {
    public UsersPatchFunction() throws Exception {}
    @Override
    protected void handle(HttpRequest request, HttpResponse response) throws Exception {
        String userId = extractPathSegment(request, 2);
        proxyJson(response, httpProxy.proxy(HttpMethod.PATCH, authApiUrl + "/users/" + userId, readBody(request), readSessionId(request), "Auth service", null));
    }
}
