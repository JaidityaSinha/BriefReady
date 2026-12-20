package com.briefready.backend.service;

import com.briefready.backend.dto.response.EvidenceDTO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class EvidenceValidationServiceTest {

    private EvidenceValidationService validator;

    @BeforeEach
    void setUp() {
        validator = new EvidenceValidationService();
    }

    @Test
    void shouldAcceptValidEvidence() {
        String request = "Build a website with login functionality.";

        EvidenceDTO evidence = EvidenceDTO.builder()
                .tempId("E1")
                .text("login functionality")
                .startOffset(21)
                .endOffset(40)
                .build();

        assertTrue(validator.isValid(request, evidence));
    }

    @Test
    void shouldRejectIncorrectEvidenceText() {
        String request = "Build a website with login functionality.";

        EvidenceDTO evidence = EvidenceDTO.builder()
                .tempId("E1")
                .text("payment functionality")
                .startOffset(22)
                .endOffset(41)
                .build();

        assertFalse(validator.isValid(request, evidence));
    }

    @Test
    void shouldRejectOutOfBoundsOffsets() {
        String request = "Build a website.";

        EvidenceDTO evidence = EvidenceDTO.builder()
                .tempId("E1")
                .text("website")
                .startOffset(10)
                .endOffset(100)
                .build();

        assertFalse(validator.isValid(request, evidence));
    }

    @Test
    void shouldRejectMissingOffsets() {
        EvidenceDTO evidence = EvidenceDTO.builder()
                .tempId("E1")
                .text("website")
                .build();

        assertFalse(validator.isValid("Build a website.", evidence));
    }

    @Test
    void shouldHandleUnicodeCharacters() {
        String request = "Build a café website.";

        int start = request.codePointCount(
                0, request.indexOf("café")
        );

        EvidenceDTO evidence = EvidenceDTO.builder()
                .tempId("E1")
                .text("café")
                .startOffset(start)
                .endOffset(start + 4)
                .build();

        assertTrue(validator.isValid(request, evidence));
    }
}
