package com.briefready.backend.service;

import com.briefready.backend.dto.request.AnalysisRequest;
import com.briefready.backend.dto.request.AiScopeDriftRequestDTO;
import com.briefready.backend.dto.request.AdversarialBriefAiRequestDTO;
import com.briefready.backend.dto.response.AnalysisResponseDTO;
import com.briefready.backend.dto.response.AdversarialAiResponseDTO;
import com.briefready.backend.dto.response.ScopeDriftResponseDTO;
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

    public ScopeDriftResponseDTO analyzeScopeDrift(
            AiScopeDriftRequestDTO request) {

        return aiRestClient.post()
                .uri("/api/v1/scope-drift/analyze")
                .contentType(MediaType.APPLICATION_JSON)
                .body(request)
                .retrieve()
                .body(ScopeDriftResponseDTO.class);
    }

    public AdversarialAiResponseDTO analyzeAdversarialBrief(
            AdversarialBriefAiRequestDTO request) {
        return aiRestClient.post()
                .uri("/api/v1/adversarial/analyze")
                .contentType(MediaType.APPLICATION_JSON)
                .body(request)
                .retrieve()
                .body(AdversarialAiResponseDTO.class);
    }

    public com.briefready.backend.dto.response.AdversarialCorrelationResponseDTO correlateAdversarialFindings(
            com.briefready.backend.dto.request.AdversarialCorrelationRequestDTO request) {
        return aiRestClient.post().uri("/api/v1/adversarial/correlate")
                .contentType(MediaType.APPLICATION_JSON).body(request)
                .retrieve().body(com.briefready.backend.dto.response.AdversarialCorrelationResponseDTO.class);
    }
}
