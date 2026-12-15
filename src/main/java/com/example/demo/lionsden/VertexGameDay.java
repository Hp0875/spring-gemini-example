package com.example.demo.lionsden;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import com.google.auth.oauth2.GoogleCredentials;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import java.net.URI;
import java.net.http.*;
import java.time.Duration;
import java.util.*;

/** Calls the Google Cloud Vertex AI REST endpoint using application default credentials. */
@Service
public class VertexGameDay {
    private final String project, location, model;
    private final ObjectMapper json;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(15)).build();
    public VertexGameDay(@Value("${GOOGLE_CLOUD_PROJECT:${spring.cloud.gcp.project-id:}}") String project,
                         @Value("${LIONS_VERTEX_LOCATION:global}") String location,
                         @Value("${LIONS_VERTEX_MODEL:gemini-3.5-flash}") String model) {
        this.project = project; this.location = location; this.model = model; this.json = tools.jackson.databind.json.JsonMapper.builder().build();
    }
    public String generate(String prompt) throws Exception {
        if (!project.matches("[a-z][a-z0-9-]{4,29}") || !location.matches("[a-z0-9-]+") || !model.matches("[a-zA-Z0-9._-]+"))
            throw new IllegalStateException("Set a valid Google Cloud project, Vertex location and model");
        GoogleCredentials credentials = GoogleCredentials.getApplicationDefault()
            .createScoped(List.of("https://www.googleapis.com/auth/cloud-platform"));
        credentials.refreshIfExpired();
        var token = credentials.getAccessToken();
        if (token == null) {
            throw new IllegalStateException("Google access token unavailable");
        }
        String host = location.equals("global") ? "aiplatform.googleapis.com" : location + "-aiplatform.googleapis.com";
        URI uri = URI.create("https://" + host + "/v1/projects/" + project + "/locations/" + location
            + "/publishers/google/models/" + model + ":generateContent");
        String body = json.writeValueAsString(Map.of("contents", List.of(Map.of("role", "user", "parts", List.of(Map.of("text", prompt)))),
            "generationConfig", Map.of("maxOutputTokens", 4096)));
        HttpRequest request = HttpRequest.newBuilder(uri).timeout(Duration.ofSeconds(90))
            .header("Authorization", "Bearer " + token.getTokenValue())
            .header("Content-Type", "application/json").POST(HttpRequest.BodyPublishers.ofString(body)).build();
        HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());
        if (response.statusCode() != 200) throw new IllegalStateException("Vertex AI HTTP " + response.statusCode());
        StringBuilder result = new StringBuilder();
        for (JsonNode part : json.readTree(response.body()).path("candidates").path(0).path("content").path("parts")) {
            if (!part.path("thought").asBoolean(false) && part.has("text")) result.append(part.path("text").asText());
        }
        return result.toString();
    }
}
