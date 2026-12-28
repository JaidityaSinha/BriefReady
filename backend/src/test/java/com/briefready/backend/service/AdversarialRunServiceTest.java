package com.briefready.backend.service;

import com.briefready.backend.entity.AdversarialRun;
import com.briefready.backend.entity.AdversarialAnalystExecution;
import com.briefready.backend.entity.AdversarialFinding;
import com.briefready.backend.entity.Project;
import com.briefready.backend.entity.UserAccount;
import com.briefready.backend.enums.AdversarialRunStatus;
import com.briefready.backend.enums.AdversarialAnalystStatus;
import com.briefready.backend.exception.ResourceConflictException;
import com.briefready.backend.repository.*;
import com.briefready.backend.security.AuthenticatedUser;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;

import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class AdversarialRunServiceTest {
    @Test
    void persistsSnapshotAndSchedulesWorkerAfterStart() {
        UUID projectId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        UUID runId = UUID.randomUUID();
        Project project = Project.builder().id(projectId).name("Store").originalRequest("Build a store.").build();
        UserAccount actor = UserAccount.builder().id(userId).email("owner@example.com")
                .displayName("Owner").passwordHash("hash").build();
        ProjectRepository projects = mock(ProjectRepository.class);
        UserAccountRepository users = mock(UserAccountRepository.class);
        AdversarialRunRepository runs = mock(AdversarialRunRepository.class);
        AdversarialFindingRepository findings = mock(AdversarialFindingRepository.class);
        AdversarialContextSnapshotService snapshots = mock(AdversarialContextSnapshotService.class);
        AdversarialRunWorker worker = mock(AdversarialRunWorker.class);
        when(projects.findByIdForUpdate(projectId)).thenReturn(Optional.of(project));
        when(runs.existsByProjectIdAndStatusIn(projectId, Set.of(
                AdversarialRunStatus.PENDING, AdversarialRunStatus.RUNNING))).thenReturn(false);
        when(users.findById(userId)).thenReturn(Optional.of(actor));
        when(snapshots.capture(projectId)).thenReturn(
                new AdversarialContextSnapshotService.CapturedSnapshot("{\"requirements\":[]}", "hash", null));
        when(runs.save(any(AdversarialRun.class))).thenAnswer(invocation -> {
            AdversarialRun run = invocation.getArgument(0);
            run.setId(runId);
            return run;
        });
        var service = new AdversarialRunService(projects, users, runs, findings,
                snapshots, worker, new ObjectMapper(), mock(AdversarialAnalystExecutionRepository.class),
                mock(AdversarialRunStateService.class));

        var response = service.start(projectId,
                new AuthenticatedUser(userId, actor.getEmail(), actor.getDisplayName(), UUID.randomUUID()));

        assertEquals(runId, response.id());
        assertEquals(AdversarialRunStatus.PENDING, response.status());
        assertEquals("hash", response.contentHash());
        verify(worker).execute(runId);
        verify(runs).save(any(AdversarialRun.class));
    }

    @Test
    void rejectsSecondActiveRunBeforeTakingAnotherSnapshot() {
        UUID projectId = UUID.randomUUID();
        Project project = Project.builder().id(projectId).build();
        ProjectRepository projects = mock(ProjectRepository.class);
        AdversarialRunRepository runs = mock(AdversarialRunRepository.class);
        AdversarialContextSnapshotService snapshots = mock(AdversarialContextSnapshotService.class);
        when(projects.findByIdForUpdate(projectId)).thenReturn(Optional.of(project));
        when(runs.existsByProjectIdAndStatusIn(projectId, Set.of(
                AdversarialRunStatus.PENDING, AdversarialRunStatus.RUNNING))).thenReturn(true);
        var service = new AdversarialRunService(projects, mock(UserAccountRepository.class), runs,
                mock(AdversarialFindingRepository.class), snapshots, mock(AdversarialRunWorker.class),
                new ObjectMapper(), mock(AdversarialAnalystExecutionRepository.class), mock(AdversarialRunStateService.class));

        assertThrows(ResourceConflictException.class, () -> service.start(projectId,
                new AuthenticatedUser(UUID.randomUUID(), "owner@example.com", "Owner", UUID.randomUUID())));
        verifyNoInteractions(snapshots);
    }

    @Test
    void getDoesNotExposePrivateContextOrSupportingEvidence() {
        UUID projectId = UUID.randomUUID();
        UUID runId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        Project project = Project.builder().id(projectId).build();
        UserAccount creator = UserAccount.builder().id(userId).email("owner@example.com")
                .displayName("Owner").passwordHash("hash").build();
        AdversarialRun run = AdversarialRun.builder().id(runId).project(project).createdBy(creator)
                .status(AdversarialRunStatus.COMPLETED)
                .contextSnapshot("{\"originalRequest\":\"PRIVATE SOURCE CONTEXT\"}").contentHash("hash").build();
        AdversarialFinding finding = AdversarialFinding.builder().id(UUID.randomUUID()).run(run)
                .analyst("SECURITY").analysts("[\"SECURITY\"]").title("Finding")
                .failureScenario("A user could access another account.")
                .affectedRequirementIds("[]").evidence("[\"PRIVATE SUPPORTING EXCERPT\"]")
                .severity("HIGH").likelihood("MEDIUM").confidence(.8).priority("HIGH")
                .riskBasis("CONDITIONAL").assumptions("[]").openQuestions("[]")
                .suggestedMitigation("Check ownership.").reviewStatus(com.briefready.backend.enums.AdversarialReviewStatus.PENDING)
                .originalOutput("[\"PRIVATE RAW ANALYST OUTPUT\"]").build();
        AdversarialRunRepository runs = mock(AdversarialRunRepository.class);
        AdversarialFindingRepository findings = mock(AdversarialFindingRepository.class);
        AdversarialAnalystExecutionRepository analystExecutions = mock(AdversarialAnalystExecutionRepository.class);
        when(runs.findByIdAndProjectId(runId, projectId)).thenReturn(Optional.of(run));
        when(findings.findByRunIdAndMergedIntoFindingIdIsNullOrderByCreatedAtAsc(runId)).thenReturn(java.util.List.of(finding));
        when(analystExecutions.findByRunIdOrderByAnalystAsc(runId)).thenReturn(java.util.List.of());
        var service = new AdversarialRunService(mock(ProjectRepository.class), mock(UserAccountRepository.class),
                runs, findings, mock(AdversarialContextSnapshotService.class), mock(AdversarialRunWorker.class),
                new ObjectMapper(), analystExecutions, mock(AdversarialRunStateService.class));

        String serializedResponse = new ObjectMapper().valueToTree(service.get(projectId, runId)).toString();

        assertFalse(serializedResponse.contains("contextSnapshot"));
        assertFalse(serializedResponse.contains("PRIVATE SOURCE CONTEXT"));
        assertFalse(serializedResponse.contains("PRIVATE SUPPORTING EXCERPT"));
        assertFalse(serializedResponse.contains("PRIVATE RAW ANALYST OUTPUT"));
    }

    @Test
    void reloadReturnsCompletedAnalystEvenWhenThereAreNoFindingNodes() {
        UUID projectId = UUID.randomUUID();
        UUID runId = UUID.randomUUID();
        Project project = Project.builder().id(projectId).build();
        UserAccount creator = UserAccount.builder().id(UUID.randomUUID()).build();
        AdversarialRun run = AdversarialRun.builder().id(runId).project(project).createdBy(creator)
                .status(AdversarialRunStatus.COMPLETED).build();
        AdversarialAnalystExecution completed = AdversarialAnalystExecution.builder()
                .analyst("SECURITY").status(AdversarialAnalystStatus.COMPLETED)
                .attempts(1).completedAt(LocalDateTime.now()).build();
        AdversarialRunRepository runs = mock(AdversarialRunRepository.class);
        AdversarialFindingRepository findings = mock(AdversarialFindingRepository.class);
        AdversarialAnalystExecutionRepository analystExecutions = mock(AdversarialAnalystExecutionRepository.class);
        when(runs.findByIdAndProjectId(runId, projectId)).thenReturn(Optional.of(run));
        when(findings.findByRunIdAndMergedIntoFindingIdIsNullOrderByCreatedAtAsc(runId)).thenReturn(List.of());
        when(analystExecutions.findByRunIdOrderByAnalystAsc(runId)).thenReturn(List.of(completed));
        var service = new AdversarialRunService(mock(ProjectRepository.class), mock(UserAccountRepository.class),
                runs, findings, mock(AdversarialContextSnapshotService.class), mock(AdversarialRunWorker.class),
                new ObjectMapper(), analystExecutions, mock(AdversarialRunStateService.class));

        var response = service.get(projectId, runId);

        assertEquals(AdversarialRunStatus.COMPLETED, response.status());
        assertEquals(AdversarialAnalystStatus.COMPLETED, response.analysts().getFirst().status());
        assertNotNull(response.analysts().getFirst().completedAt());
        assertTrue(response.findings().isEmpty());
    }

    @Test
    void retriesOnlyFailedAnalystAndPreservesSnapshot() {
        UUID projectId=UUID.randomUUID(),runId=UUID.randomUUID();
        Project project=Project.builder().id(projectId).build();
        AdversarialRun run=AdversarialRun.builder().id(runId).project(project).status(AdversarialRunStatus.PARTIALLY_COMPLETED).build();
        ProjectRepository projects=mock(ProjectRepository.class);
        AdversarialRunRepository runs=mock(AdversarialRunRepository.class);
        AdversarialAnalystExecutionRepository executions=mock(AdversarialAnalystExecutionRepository.class);
        AdversarialRunWorker worker=mock(AdversarialRunWorker.class);
        AdversarialRunStateService state=mock(AdversarialRunStateService.class);
        when(runs.findByIdAndProjectId(runId,projectId)).thenReturn(Optional.of(run));
        when(projects.findByIdForUpdate(projectId)).thenReturn(Optional.of(project));
        when(runs.existsByProjectIdAndStatusIn(projectId,Set.of(AdversarialRunStatus.PENDING,AdversarialRunStatus.RUNNING))).thenReturn(false);
        when(executions.findByRunIdAndAnalyst(runId,"SECURITY")).thenReturn(Optional.of(
                AdversarialAnalystExecution.builder().analyst("SECURITY").status(AdversarialAnalystStatus.FAILED).build()));
        when(state.analystStarted(runId,"SECURITY",true)).thenReturn("immutable snapshot");
        var service=new AdversarialRunService(projects,mock(UserAccountRepository.class),runs,
                mock(AdversarialFindingRepository.class),mock(AdversarialContextSnapshotService.class),worker,
                new ObjectMapper(),executions,state);

        service.retry(projectId,runId,"SECURITY");

        verify(worker).retryPrepared(runId,"SECURITY","immutable snapshot");
        verify(worker,never()).execute(any());
    }
}
