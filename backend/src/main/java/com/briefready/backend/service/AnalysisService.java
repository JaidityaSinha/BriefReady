package com.briefready.backend.service;

import com.briefready.backend.dto.request.AnalysisRequest;
import com.briefready.backend.dto.response.AnalysisResponseDTO;
import com.briefready.backend.dto.response.EvidenceDTO;
import com.briefready.backend.dto.response.PersistedAnalysisResponseDTO;
import com.briefready.backend.dto.response.RequirementAnalysisDTO;
import org.springframework.stereotype.Service;

import java.util.UUID;

@Service
public class AnalysisService {

    private final AiServiceClient aiServiceClient;
    private final EvidenceValidationService evidenceValidationService;
    private final AnalysisIntegrityService analysisIntegrityService;
    private final AnalysisPersistenceService analysisPersistenceService;

    public AnalysisService(
            AiServiceClient aiServiceClient,
            EvidenceValidationService evidenceValidationService,
            AnalysisIntegrityService analysisIntegrityService,
            AnalysisPersistenceService analysisPersistenceService) {

        this.aiServiceClient = aiServiceClient;
        this.evidenceValidationService = evidenceValidationService;
        this.analysisIntegrityService = analysisIntegrityService;
        this.analysisPersistenceService = analysisPersistenceService;
    }

    public PersistedAnalysisResponseDTO analyze(
            AnalysisRequest request, UUID ownerUserId) {

        AnalysisResponseDTO response = aiServiceClient.analyze(request);

        // Validate structure, IDs and graph references
        analysisIntegrityService.validate(response);

        // Validate evidence against the original request
        validateEvidence(request.getProjectRequest(), response);

        var project = analysisPersistenceService.persistAnalysis(
                request.getProjectRequest(), response, ownerUserId);

        return PersistedAnalysisResponseDTO.builder()
                .projectId(project.getId())
                .analysis(response)
                .build();
    }

    private void validateEvidence(
            String originalRequest,
            AnalysisResponseDTO response) {

        if (response.getRequirements() == null) {
            throw new IllegalStateException(
                    "AI returned an invalid analysis response"
            );
        }

        for (RequirementAnalysisDTO requirement : response.getRequirements()) {

            if (requirement.getEvidence() == null) {
                throw new IllegalStateException(
                        "Evidence is missing for requirement: "
                                + requirement.getTempId()
                );
            }

            for (EvidenceDTO evidence : requirement.getEvidence()) {

                if (!evidenceValidationService.isValid(
                        originalRequest, evidence)) {

                    throw new IllegalStateException(
                            "Invalid evidence for requirement: "
                                    + requirement.getTempId()
                    );
                }
            }
        }
    }
}
