package com.briefready.backend.service;

import com.briefready.backend.dto.request.AnalysisRequest;
import com.briefready.backend.dto.response.AnalysisResponseDTO;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

@Component
public class AiServiceClient {

    private final RestClient aiRestClient;

    public AiServiceClient(RestClient aiRestClient) {
        this.aiRestClient = aiRestClient;
    }

    public AnalysisResponseDTO analyze(AnalysisRequest request) {

        return aiRestClient.post()
                .uri("/api/v1/analyze")
                .contentType(MediaType.APPLICATION_JSON)
                .body(request)
                .retrieve()
                .body(AnalysisResponseDTO.class);
    }
}
