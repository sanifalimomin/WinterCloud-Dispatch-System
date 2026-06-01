package com.wintersoft.wcds.functions;

import com.google.cloud.functions.HttpRequest;
import com.google.cloud.functions.HttpResponse;
import org.springframework.http.HttpMethod;

public class AuthRegisterFunction extends BaseEndpointFunction {
    public AuthRegisterFunction() throws Exception {}
    @Override
    protected void handle(HttpRequest request, HttpResponse response) throws Exception {
        proxyJson(response, httpProxy.proxy(HttpMethod.POST, authApiUrl + "/auth/register", readBody(request), null, "Auth service", null));
    }
}
