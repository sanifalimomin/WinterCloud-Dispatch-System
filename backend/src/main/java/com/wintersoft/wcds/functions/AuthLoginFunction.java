package com.wintersoft.wcds.functions;

import com.google.cloud.functions.HttpRequest;
import com.google.cloud.functions.HttpResponse;
import org.springframework.http.HttpMethod;

public class AuthLoginFunction extends BaseEndpointFunction {
    public AuthLoginFunction() throws Exception {}
    @Override
    protected void handle(HttpRequest request, HttpResponse response) throws Exception {
        proxyJson(response, httpProxy.proxy(HttpMethod.POST, authApiUrl + "/auth/login", readBody(request), null, "Auth service", null));
    }
}
