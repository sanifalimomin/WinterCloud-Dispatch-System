package com.wintersoft.wcds.functions;

import com.google.cloud.functions.HttpRequest;
import com.google.cloud.functions.HttpResponse;

import java.util.Map;

public class BookingsGetFunction extends BaseEndpointFunction {
    public BookingsGetFunction() throws Exception {}
    @Override
    protected void handle(HttpRequest request, HttpResponse response) throws Exception {
        Map<String, Object> session = sessions.validate(readSessionId(request));
        writeJson(response, 200, Map.of("bookings", firestore.listBookings(
                value(session, "role"),
                value(session, "user_id"),
                firstQuery(request, "status"),
                firstQuery(request, "date")
        )));
    }
}
