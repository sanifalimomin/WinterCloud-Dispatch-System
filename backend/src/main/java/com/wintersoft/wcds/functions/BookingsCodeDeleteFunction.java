package com.wintersoft.wcds.functions;

import com.google.cloud.functions.HttpRequest;
import com.google.cloud.functions.HttpResponse;

import java.util.Map;

public class BookingsCodeDeleteFunction extends BaseEndpointFunction {
    public BookingsCodeDeleteFunction() throws Exception {}
    @Override
    protected void handle(HttpRequest request, HttpResponse response) throws Exception {
        String code = extractPathSegment(request, 2);
        Map<String, Object> booking = firestore.getBooking(code);
        if (booking == null) {
            writeJson(response, 404, Map.of("error", "Booking not found"));
            return;
        }
        firestore.deleteBooking(code);
        writeJson(response, 200, Map.of("deleted", true));
    }
}
