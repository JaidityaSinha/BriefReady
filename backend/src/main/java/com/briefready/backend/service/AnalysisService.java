package com.briefready.backend.service;

import com.briefready.backend.dto.request.AnalysisRequest;
import com.briefready.backend.dto.response.AnalysisResponseDTO;
import org.springframework.stereotype.Service;

@Service
public class AnalysisService {

    private final AiServiceClient aiServiceClient;

    public AnalysisService(AiServiceClient aiServiceClient) {
        this.aiServiceClient = aiServiceClient;
    }

    public AnalysisResponseDTO analyze(AnalysisRequest request) {
        return aiServiceClient.analyze(request);
    }
}
