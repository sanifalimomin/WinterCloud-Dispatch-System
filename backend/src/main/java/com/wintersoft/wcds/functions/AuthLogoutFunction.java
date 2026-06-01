package com.wintersoft.wcds.functions;

import com.google.cloud.functions.HttpRequest;
import com.google.cloud.functions.HttpResponse;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;

import java.util.Map;

public class AuthLogoutFunction extends BaseEndpointFunction {
    public AuthLogoutFunction() throws Exception {}
    @Override
    protected void handle(HttpRequest request, HttpResponse response) throws Exception {
        sessions.invalidate(readSessionId(request));
        ResponseCookie clear = ResponseCookie.from("wcds_session", "")
                .httpOnly(true)
                .secure(true)
                .path("/")
                .maxAge(0)
                .sameSite("None")
                .build();
        response.appendHeader(HttpHeaders.SET_COOKIE, clear.toString());
        writeJson(response, 200, Map.of("status", "logged_out"));
    }
}
