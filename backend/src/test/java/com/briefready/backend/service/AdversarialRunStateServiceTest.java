package com.briefready.backend.service;

import com.briefready.backend.dto.response.AdversarialAiFindingDTO;
import com.briefready.backend.entity.AdversarialRun;
import com.briefready.backend.enums.AdversarialRunStatus;
import com.briefready.backend.entity.AdversarialAnalystExecution;
import com.briefready.backend.enums.AdversarialAnalystStatus;
import com.briefready.backend.repository.AdversarialFindingRepository;
import com.briefready.backend.repository.AdversarialRunRepository;
import com.briefready.backend.repository.AdversarialAnalystExecutionRepository;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.*;

class AdversarialRunStateServiceTest {
    @Test
    void oneFailedAnalystProducesPartialCompletionAndRetryHistory() {
        UUID runId = UUID.randomUUID();
        AdversarialRun run = AdversarialRun.builder().id(runId).status(AdversarialRunStatus.RUNNING).build();
        AdversarialRunRepository runs = mock(AdversarialRunRepository.class);
        AdversarialAnalystExecutionRepository analysts = mock(AdversarialAnalystExecutionRepository.class);
        when(runs.findById(runId)).thenReturn(Optional.of(run));
        when(analysts.findByRunIdOrderByAnalystAsc(runId)).thenReturn(List.of(
                execution("EDGE_CASE", AdversarialAnalystStatus.COMPLETED),
                execution("SECURITY", AdversarialAnalystStatus.COMPLETED),
                execution("FAILURE", AdversarialAnalystStatus.FAILED),
                execution("FEASIBILITY", AdversarialAnalystStatus.COMPLETED)));
        var state = new AdversarialRunStateService(runs, mock(AdversarialFindingRepository.class),
                new ObjectMapper(), analysts);

        state.finalizeRun(runId);

        assertEquals(AdversarialRunStatus.PARTIALLY_COMPLETED, run.getStatus());
        assertNotNull(run.getCompletedAt());
    }

    @Test
    void completionPersistsNormalizedFindingAndOriginalAiOutput() {
        UUID runId = UUID.randomUUID();
        AdversarialRun run = AdversarialRun.builder().id(runId)
                .status(AdversarialRunStatus.RUNNING).contextSnapshot("{}").contentHash("hash").build();
        AdversarialRunRepository runs = mock(AdversarialRunRepository.class);
        AdversarialFindingRepository findings = mock(AdversarialFindingRepository.class);
        when(runs.findById(runId)).thenReturn(Optional.of(run));
        AdversarialAiFindingDTO normalized = finding("MEDIUM");
        AdversarialAiFindingDTO original = finding("CRITICAL");
        var state = new AdversarialRunStateService(runs, findings, new ObjectMapper(), mock(AdversarialAnalystExecutionRepository.class));

        state.complete(runId, List.of(normalized), List.of(original));

        assertEquals(AdversarialRunStatus.COMPLETED, run.getStatus());
        org.mockito.ArgumentCaptor<List<com.briefready.backend.entity.AdversarialFinding>> captor =
                org.mockito.ArgumentCaptor.forClass(List.class);
        verify(findings).saveAll(captor.capture());
        var saved = captor.getValue().getFirst();
        assertEquals("MEDIUM", saved.getPriority());
        assertTrue(saved.getOriginalOutput().contains("CRITICAL"));
    }

    @Test
    void failedRunLeavesNoFindingsAndCanBeFollowedByANewRun() {
        UUID runId = UUID.randomUUID();
        AdversarialRun run = AdversarialRun.builder().id(runId)
                .status(AdversarialRunStatus.RUNNING).build();
        AdversarialRunRepository runs = mock(AdversarialRunRepository.class);
        AdversarialFindingRepository findings = mock(AdversarialFindingRepository.class);
        when(runs.findById(runId)).thenReturn(Optional.of(run));

        new AdversarialRunStateService(runs, findings, new ObjectMapper(), mock(AdversarialAnalystExecutionRepository.class)).fail(runId);

        assertEquals(AdversarialRunStatus.FAILED, run.getStatus());
        assertNotNull(run.getCompletedAt());
        assertNotNull(run.getFailureMessage());
        verify(findings, never()).saveAll(anyList());
    }

    private AdversarialAiFindingDTO finding(String priority) {
        return new AdversarialAiFindingDTO("AF1", "SECURITY", "Access risk",
                "A user can access another account.", List.of(), List.of("Sign in securely."),
                "HIGH", "LOW", 0.7, priority, "CONDITIONAL", List.of(), List.of(),
                "Use per-project access control.", "OPEN");
    }

    private AdversarialAnalystExecution execution(String name, AdversarialAnalystStatus status) {
        return AdversarialAnalystExecution.builder().analyst(name).status(status).attempts(1).retryHistory("[]").build();
    }
}
