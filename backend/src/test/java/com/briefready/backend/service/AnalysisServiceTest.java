package com.briefready.backend.service;

import com.briefready.backend.dto.request.AnalysisRequest;
import com.briefready.backend.dto.response.*;
import com.briefready.backend.entity.Project;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

class AnalysisServiceTest {

    @Test
    void persistsOnlyValidatedAnalysisAndReturnsPermanentProjectId() {
        AiServiceClient aiServiceClient = mock(AiServiceClient.class);
        AnalysisPersistenceService persistenceService =
                mock(AnalysisPersistenceService.class);
        AnalysisResponseDTO analysis = AnalysisResponseDTO.builder()
                .projectOverview("Login feature")
                .requirements(List.of(RequirementAnalysisDTO.builder()
                        .tempId("R1")
                        .title("Login")
                        .classification("EXPLICIT")
                        .evidence(List.of(EvidenceDTO.builder()
                                .tempId("E1")
                                .text("login")
                                .startOffset(6)
                                .endOffset(11)
                                .build()))
                        .build()))
                .build();
        UUID projectId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();

        when(aiServiceClient.analyze(any(AnalysisRequest.class)))
                .thenReturn(analysis);
        when(persistenceService.persistAnalysis(anyString(), same(analysis), eq(userId)))
                .thenReturn(Project.builder().id(projectId).build());

        AnalysisService service = new AnalysisService(
                aiServiceClient,
                new EvidenceValidationService(),
                new AnalysisIntegrityService(),
                persistenceService);
        AnalysisRequest request = new AnalysisRequest();
        request.setProjectRequest("Build login");

        PersistedAnalysisResponseDTO result = service.analyze(request, userId);

        assertEquals(projectId, result.getProjectId());
        assertEquals(analysis, result.getAnalysis());
        verify(persistenceService).persistAnalysis("Build login", analysis, userId);
    }

    @Test
    void doesNotPersistAnalysisWithInvalidEvidence() {
        AiServiceClient aiServiceClient = mock(AiServiceClient.class);
        AnalysisPersistenceService persistenceService =
                mock(AnalysisPersistenceService.class);
        AnalysisResponseDTO analysis = AnalysisResponseDTO.builder()
                .requirements(List.of(RequirementAnalysisDTO.builder()
                        .tempId("R1")
                        .title("Login")
                        .classification("EXPLICIT")
                        .evidence(List.of(EvidenceDTO.builder()
                                .tempId("E1")
                                .text("register")
                                .startOffset(6)
                                .endOffset(11)
                                .build()))
                        .build()))
                .build();
        when(aiServiceClient.analyze(any(AnalysisRequest.class)))
                .thenReturn(analysis);
        AnalysisService service = new AnalysisService(
                aiServiceClient,
                new EvidenceValidationService(),
                new AnalysisIntegrityService(),
                persistenceService);
        AnalysisRequest request = new AnalysisRequest();
        request.setProjectRequest("Build login");

        org.junit.jupiter.api.Assertions.assertThrows(
                IllegalStateException.class,
                () -> service.analyze(request, UUID.randomUUID()));
        verifyNoInteractions(persistenceService);
    }
}
