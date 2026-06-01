package com.wintersoft.wcds.functions;

import com.google.cloud.functions.HttpRequest;
import com.google.cloud.functions.HttpResponse;

import java.util.Map;

public class ServicesGetFunction extends BaseEndpointFunction {
    public ServicesGetFunction() throws Exception {}
    @Override
    protected void handle(HttpRequest request, HttpResponse response) throws Exception {
        writeJson(response, 200, Map.of("services", firestore.listServices(firstQuery(request, "status"))));
    }
}
