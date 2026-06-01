package com.wintersoft.wcds.config;

import com.google.auth.oauth2.GoogleCredentials;
import com.google.cloud.firestore.Firestore;
import com.google.cloud.firestore.FirestoreOptions;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.PathMatchConfigurer;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

@Configuration
public class AppConfig {

    @Value("${WCDS_GCP_PROJECT_ID:}")
    private String gcpProjectId;

    @Value("${WCDS_FIRESTORE_DATABASE:(default)}")
    private String firestoreDatabase;

    @Value("${GCP_CREDENTIALS_JSON:}")
    private String gcpCredentialsJson;

    @Bean
    public Firestore firestore() throws IOException {
        FirestoreOptions.Builder builder = FirestoreOptions.newBuilder();
        if (!gcpProjectId.isBlank()) {
            builder.setProjectId(gcpProjectId);
        }
        if (!firestoreDatabase.isBlank() && !firestoreDatabase.equals("(default)")) {
            builder.setDatabaseId(firestoreDatabase);
        }
        if (!gcpCredentialsJson.isBlank()) {
            GoogleCredentials credentials = GoogleCredentials.fromStream(
                new ByteArrayInputStream(gcpCredentialsJson.getBytes(StandardCharsets.UTF_8))
            );
            builder.setCredentials(credentials);
        }
        return builder.build().getService();
    }

    @Bean
    public RestTemplate restTemplate() {
        return new RestTemplate();
    }

    @Bean
    public WebMvcConfigurer webMvcConfigurer() {
        return new WebMvcConfigurer() {
            @Override
            public void configurePathMatch(PathMatchConfigurer configurer) {
                configurer.addPathPrefix("/api",
                        c -> c.isAnnotationPresent(RestController.class));
            }

            @Override
            public void addCorsMappings(CorsRegistry registry) {
                registry.addMapping("/**")
                        .allowedOriginPatterns("http://localhost:*", "http://127.0.0.1:*", "https://*.run.app")
                        .allowedMethods("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS")
                        .allowedHeaders("*")
                        .allowCredentials(true);
            }
        };
    }
}
