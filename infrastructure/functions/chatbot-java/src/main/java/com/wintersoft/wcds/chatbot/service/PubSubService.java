package com.wintersoft.wcds.chatbot.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.google.api.core.ApiFuture;
import com.google.cloud.pubsub.v1.Publisher;
import com.google.protobuf.ByteString;
import com.google.pubsub.v1.PubsubMessage;
import com.google.pubsub.v1.TopicName;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Instant;
import java.util.HashMap;
import java.util.Map;

public class PubSubService {

    private static final Logger logger = LoggerFactory.getLogger(PubSubService.class);
    private static final ObjectMapper objectMapper = new ObjectMapper()
        .registerModule(new JavaTimeModule());

    private final String projectId;
    private final String topicName;

    public PubSubService() {
        this.projectId = System.getenv("GCP_PROJECT_ID");
        this.topicName = System.getenv().getOrDefault("PUBSUB_ISSUES_TOPIC", "wcds-issues");
    }

    public void publishIssue(String issueTicketID, String bookingReferenceCode,
                              String clientID, String serviceAccessCode, String message) {
        Publisher publisher = null;
        try {
            TopicName topic = TopicName.of(projectId, topicName);
            publisher = Publisher.newBuilder(topic).build();

            Map<String, Object> issueData = new HashMap<>();
            issueData.put("issueTicketID", issueTicketID);
            issueData.put("bookingReferenceCode", bookingReferenceCode);
            issueData.put("clientID", clientID);
            issueData.put("serviceAccessCode", serviceAccessCode);
            issueData.put("message", message);
            issueData.put("timestamp", Instant.now().toString());

            String jsonMessage = objectMapper.writeValueAsString(issueData);
            ByteString data = ByteString.copyFromUtf8(jsonMessage);

            PubsubMessage pubsubMessage = PubsubMessage.newBuilder()
                .setData(data)
                .build();

            ApiFuture<String> future = publisher.publish(pubsubMessage);
            String messageId = future.get();
            logger.info("Published issue to Pub/Sub, messageId: {}", messageId);

        } catch (Exception e) {
            logger.error("Error publishing issue to Pub/Sub", e);
            throw new RuntimeException("Failed to publish issue", e);
        } finally {
            if (publisher != null) {
                try {
                    publisher.shutdown();
                } catch (Exception e) {
                    logger.warn("Error shutting down publisher", e);
                }
            }
        }
    }
}
