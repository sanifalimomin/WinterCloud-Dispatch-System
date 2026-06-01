package com.wintersoft.wcds.functions;

import com.google.cloud.functions.HttpRequest;
import com.google.cloud.functions.HttpResponse;

import java.util.Map;

public class AuthMeFunction extends BaseEndpointFunction {
    public AuthMeFunction() throws Exception {}
    @Override
    protected void handle(HttpRequest request, HttpResponse response) throws Exception {
        Map<String, Object> session = sessions.validate(readSessionId(request));
        writeJson(response, 200, Map.of(
                "user_id", session.get("user_id"),
                "role", session.get("role"),
                "email", session.getOrDefault("email", "")
        ));
    }
}
