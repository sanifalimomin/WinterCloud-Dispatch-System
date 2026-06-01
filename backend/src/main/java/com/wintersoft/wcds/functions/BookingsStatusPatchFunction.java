package com.wintersoft.wcds.functions;

import com.google.cloud.functions.HttpRequest;
import com.google.cloud.functions.HttpResponse;

import java.util.HashMap;
import java.util.Map;

public class BookingsStatusPatchFunction extends BaseEndpointFunction {
    public BookingsStatusPatchFunction() throws Exception {}
    @Override
    protected void handle(HttpRequest request, HttpResponse response) throws Exception {
        String code = extractPathSegment(request, 2);
        Map<String, Object> booking = firestore.getBooking(code);
        if (booking == null) {
            writeJson(response, 404, Map.of("error", "Booking not found"));
            return;
        }
        Map<String, Object> body = readBody(request);
        Map<String, Object> updates = new HashMap<>();
        updates.put("status", body.get("status"));
        if (body.get("notes") != null) updates.put("completion_notes", body.get("notes"));
        if (body.get("completion_time") != null) updates.put("completion_time", body.get("completion_time"));
        firestore.updateBooking(code, updates);
        writeJson(response, 200, Map.of("status", body.get("status")));
    }
}
