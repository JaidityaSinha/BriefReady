package com.briefready.backend.service;

import com.briefready.backend.dto.response.*;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

class AnalysisIntegrityServiceTest {

    private final AnalysisIntegrityService service = new AnalysisIntegrityService();

    @Test
    void acceptsRelationshipBetweenPersistableNodesWithCompatibleTypes() {
        AnalysisResponseDTO response = analysisWithRelationship(
                "E1", "EXTRACTED_FROM");

        assertDoesNotThrow(() -> service.validate(response));
    }

    @Test
    void rejectsRelationshipWithIncompatibleNodeTypes() {
        AnalysisResponseDTO response = analysisWithRelationship(
                "E1", "CLARIFIED_BY");

        assertThrows(IllegalStateException.class,
                () -> service.validate(response));
    }

    @Test
    void rejectsRelationshipToNonPersistedNodeType() {
        AnalysisResponseDTO response = analysisWithRelationship(
                "D1", "DEPENDS_ON");
        response.setSuggestedDeliverables(List.of(
                SuggestedDeliverableDTO.builder()
                        .tempId("D1")
                        .title("Delivery")
                        .basedOn(List.of("R1"))
                        .build()));
        response.getSuggestedRelationships().get(0)
                .setType("DERIVED_FROM");

        assertThrows(IllegalStateException.class,
                () -> service.validate(response));
    }

    private AnalysisResponseDTO analysisWithRelationship(
            String targetId,
            String relationType) {

        RequirementAnalysisDTO requirement = RequirementAnalysisDTO.builder()
                .tempId("R1")
                .title("Login")
                .classification("EXPLICIT")
                .evidence(List.of(EvidenceDTO.builder()
                        .tempId("E1")
                        .text("login")
                        .startOffset(0)
                        .endOffset(5)
                        .build()))
                .build();

        return AnalysisResponseDTO.builder()
                .requirements(List.of(requirement))
                .suggestedRelationships(List.of(
                        SuggestedRelationshipDTO.builder()
                                .sourceTempId("R1")
                                .targetTempId(targetId)
                                .type(relationType)
                                .build()))
                .build();
    }
}
