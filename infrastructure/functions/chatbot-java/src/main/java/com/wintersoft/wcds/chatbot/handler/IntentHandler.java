package com.wintersoft.wcds.chatbot.handler;

import com.wintersoft.wcds.chatbot.model.DialogflowRequest;
import com.wintersoft.wcds.chatbot.model.DialogflowResponse;

public interface IntentHandler {
    DialogflowResponse handle(DialogflowRequest request);
}
