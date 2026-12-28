package com.briefready.backend.service;

import com.briefready.backend.dto.request.AdversarialFindingReviewRequest;
import com.briefready.backend.entity.*;
import com.briefready.backend.enums.AdversarialReviewStatus;
import com.briefready.backend.exception.ResourceConflictException;
import com.briefready.backend.repository.*;
import com.briefready.backend.security.AuthenticatedUser;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class AdversarialFindingReviewServiceTest {
    @Test
    void addressedFindingRequiresHumanResolution() {
        assertThrows(ResourceConflictException.class, () -> service().review(UUID.randomUUID(),UUID.randomUUID(),
                UUID.randomUUID(),new AdversarialFindingReviewRequest(AdversarialReviewStatus.ADDRESSED,null,null,null),
                new AuthenticatedUser(UUID.randomUUID(),"person@example.com","Person",UUID.randomUUID())));
    }

    @Test
    void reviewPersistsHumanDecisionAndRevisedRiskLevels() {
        UUID projectId=UUID.randomUUID(),runId=UUID.randomUUID(),findingId=UUID.randomUUID(),userId=UUID.randomUUID();
        var project=Project.builder().id(projectId).build();
        var actor=UserAccount.builder().id(userId).email("person@example.com").displayName("Person").passwordHash("hash").build();
        var run=AdversarialRun.builder().id(runId).project(project).build();
        var finding=AdversarialFinding.builder().id(findingId).run(run).aiTempId("SECURITY-AF1").analyst("SECURITY")
                .title("Access").failureScenario("Access can be misused.").severity("MEDIUM").likelihood("LOW")
                .confidence(.4).priority("LOW").riskBasis("CONDITIONAL").affectedRequirementIds("[]").evidence("[]")
                .assumptions("[]").openQuestions("[]").suggestedMitigation("Check access.").originalOutput("[]")
                .analysts("[\"SECURITY\"]").reviewStatus(AdversarialReviewStatus.PENDING).build();
        AdversarialRunRepository runs=mock(AdversarialRunRepository.class);
        AdversarialFindingRepository findings=mock(AdversarialFindingRepository.class);
        AdversarialFindingReviewEventRepository events=mock(AdversarialFindingReviewEventRepository.class);
        UserAccountRepository users=mock(UserAccountRepository.class);
        when(runs.findByIdAndProjectId(runId,projectId)).thenReturn(Optional.of(run));
        when(findings.findByIdAndRunIdForUpdate(findingId,runId)).thenReturn(Optional.of(finding));
        when(users.findById(userId)).thenReturn(Optional.of(actor));
        var service=new AdversarialFindingReviewService(findings,events,runs,users,new ObjectMapper(),new AdversarialIntegrityService(),
                mock(BriefVersioningService.class),mock(AdversarialStalenessService.class));

        var response=service.review(projectId,runId,findingId,
                new AdversarialFindingReviewRequest(AdversarialReviewStatus.ADDRESSED,"Add per-project access checks.","HIGH","MEDIUM"),
                new AuthenticatedUser(userId,actor.getEmail(),actor.getDisplayName(),UUID.randomUUID()));

        assertEquals("HIGH",response.severity());
        assertEquals("HIGH",response.priority());
        assertEquals("Add per-project access checks.",response.resolution());
        verify(events).save(any(AdversarialFindingReviewEvent.class));
    }

    @Test
    void acceptedAndRejectedDecisionsAndResponsesArePersistedAsPatchHistory() {
        UUID projectId=UUID.randomUUID(),runId=UUID.randomUUID(),findingId=UUID.randomUUID(),userId=UUID.randomUUID();
        var project=Project.builder().id(projectId).build();
        var actor=UserAccount.builder().id(userId).email("person@example.com")
                .displayName("Reviewer").passwordHash("hash").build();
        var run=AdversarialRun.builder().id(runId).project(project).build();
        var finding=AdversarialFinding.builder().id(findingId).run(run).aiTempId("SECURITY-AF1")
                .analyst("SECURITY").title("Access").failureScenario("Access can be misused.")
                .severity("MEDIUM").likelihood("LOW").confidence(.4).priority("LOW")
                .riskBasis("CONDITIONAL").affectedRequirementIds("[]").evidence("[]")
                .assumptions("[]").openQuestions("[]").suggestedMitigation("Check access.")
                .originalOutput("[]").analysts("[\"SECURITY\"]")
                .reviewStatus(AdversarialReviewStatus.PENDING).build();
        AdversarialRunRepository runs=mock(AdversarialRunRepository.class);
        AdversarialFindingRepository findings=mock(AdversarialFindingRepository.class);
        AdversarialFindingReviewEventRepository events=mock(AdversarialFindingReviewEventRepository.class);
        UserAccountRepository users=mock(UserAccountRepository.class);
        BriefVersioningService versioning=mock(BriefVersioningService.class);
        var version=BriefVersion.builder().id(UUID.randomUUID()).project(project).versionNumber(2)
                .majorVersion(1).minorVersion(0).patchVersion(1).snapshot("{}")
                .changeSummary("Adversarial review event").build();
        when(runs.findByIdAndProjectId(runId,projectId)).thenReturn(Optional.of(run));
        when(findings.findByIdAndRunIdForUpdate(findingId,runId)).thenReturn(Optional.of(finding));
        when(users.findById(userId)).thenReturn(Optional.of(actor));
        when(events.saveAndFlush(any(AdversarialFindingReviewEvent.class))).thenAnswer(invocation -> {
            var event=(AdversarialFindingReviewEvent)invocation.getArgument(0);
            return AdversarialFindingReviewEvent.builder().id(UUID.randomUUID()).finding(event.getFinding())
                    .actor(event.getActor()).eventType(event.getEventType()).status(event.getStatus())
                    .resolution(event.getResolution()).createdAt(com.briefready.backend.util.UtcDateTime.now()).build();
        });
        when(versioning.createAdversarialPatch(eq(project),anyString(),anyMap())).thenReturn(version);
        var service=new AdversarialFindingReviewService(findings,events,runs,users,new ObjectMapper(),
                new AdversarialIntegrityService(),versioning,mock(AdversarialStalenessService.class));
        var authenticated=new AuthenticatedUser(userId,actor.getEmail(),actor.getDisplayName(),UUID.randomUUID());

        service.review(projectId,runId,findingId,new AdversarialFindingReviewRequest(
                AdversarialReviewStatus.ACCEPTED,null,null,null,"Valid risk; retain this decision."),authenticated);
        service.review(projectId,runId,findingId,new AdversarialFindingReviewRequest(
                AdversarialReviewStatus.REJECTED,null,null,null,"This scenario is outside scope."),authenticated);
        service.review(projectId,runId,findingId,new AdversarialFindingReviewRequest(
                AdversarialReviewStatus.REJECTED,null,null,null,"A follow-up note.",true),authenticated);

        var saved=org.mockito.ArgumentCaptor.forClass(AdversarialFindingReviewEvent.class);
        verify(events,times(3)).save(saved.capture());
        assertEquals(List.of("ACCEPTED","REJECTED","REJECTED"),saved.getAllValues().stream()
                .map(AdversarialFindingReviewEvent::getStatus).toList());
        assertEquals(List.of("DECISION","DECISION","RESPONSE"),saved.getAllValues().stream()
                .map(AdversarialFindingReviewEvent::getEventType).toList());
        assertEquals(List.of("Valid risk; retain this decision.","This scenario is outside scope.","A follow-up note."),
                saved.getAllValues().stream().map(AdversarialFindingReviewEvent::getResolution).toList());
        assertTrue(saved.getAllValues().stream().allMatch(event -> event.getBriefVersion() == version));
        var patches=org.mockito.ArgumentCaptor.forClass(Map.class);
        verify(versioning,times(3)).createAdversarialPatch(eq(project),anyString(),patches.capture());
        assertEquals(List.of("DECISION","DECISION","RESPONSE"),patches.getAllValues().stream()
                .map(patch -> patch.get("eventType")).toList());
        assertEquals(List.of("ACCEPTED","REJECTED","REJECTED"),patches.getAllValues().stream()
                .map(patch -> patch.get("status")).toList());
        assertTrue(patches.getAllValues().stream().allMatch(patch ->
                "ADVERSARIAL_REVIEW_EVENT".equals(patch.get("patchType")) && patch.get("eventId") != null));
        assertEquals(AdversarialReviewStatus.REJECTED,finding.getReviewStatus());
        assertNull(finding.getResolutionBriefVersion());
        verify(events,times(3)).saveAndFlush(any(AdversarialFindingReviewEvent.class));
    }

    @Test
    void addressedFindingLinksItsReviewEventToTheCreatedBriefPatch() {
        UUID projectId=UUID.randomUUID(),runId=UUID.randomUUID(),findingId=UUID.randomUUID(),userId=UUID.randomUUID();
        var project=Project.builder().id(projectId).build();
        var actor=UserAccount.builder().id(userId).email("person@example.com")
                .displayName("Reviewer").passwordHash("hash").build();
        var run=AdversarialRun.builder().id(runId).project(project).build();
        var finding=AdversarialFinding.builder().id(findingId).run(run).aiTempId("SECURITY-AF1")
                .analyst("SECURITY").title("Access").failureScenario("Access can be misused.")
                .severity("MEDIUM").likelihood("LOW").confidence(.4).priority("LOW")
                .riskBasis("CONDITIONAL").affectedRequirementIds("[]").evidence("[]")
                .assumptions("[]").openQuestions("[]").suggestedMitigation("Check access.")
                .originalOutput("[]").analysts("[\"SECURITY\"]")
                .reviewStatus(AdversarialReviewStatus.ACCEPTED).build();
        var version=BriefVersion.builder().id(UUID.randomUUID()).project(project).versionNumber(3)
                .majorVersion(1).minorVersion(2).snapshot("{}")
                .changeSummary("Adversarial findings addressed: 1").build();
        AdversarialRunRepository runs=mock(AdversarialRunRepository.class);
        AdversarialFindingRepository findings=mock(AdversarialFindingRepository.class);
        AdversarialFindingReviewEventRepository events=mock(AdversarialFindingReviewEventRepository.class);
        UserAccountRepository users=mock(UserAccountRepository.class);
        BriefVersioningService versioning=mock(BriefVersioningService.class);
        when(runs.findByIdAndProjectId(runId,projectId)).thenReturn(Optional.of(run));
        when(findings.findByIdAndRunId(findingId,runId)).thenReturn(Optional.of(finding));
        when(findings.findByIdAndRunIdForUpdate(findingId,runId)).thenReturn(Optional.of(finding));
        when(users.findById(userId)).thenReturn(Optional.of(actor));
        when(versioning.createAdversarialPatch(eq(project),anyString(),anyMap())).thenReturn(version);
        var service=new AdversarialFindingReviewService(findings,events,runs,users,new ObjectMapper(),
                new AdversarialIntegrityService(),versioning,mock(AdversarialStalenessService.class));

        var result=service.review(projectId,runId,findingId,new AdversarialFindingReviewRequest(
                AdversarialReviewStatus.ADDRESSED,"Add per-project access checks.",null,null),
                new AuthenticatedUser(userId,actor.getEmail(),actor.getDisplayName(),UUID.randomUUID()));
        service.review(projectId,runId,findingId,new AdversarialFindingReviewRequest(
                AdversarialReviewStatus.ADDRESSED,"Add per-project access checks.",null,null),
                new AuthenticatedUser(userId,actor.getEmail(),actor.getDisplayName(),UUID.randomUUID()));

        var saved=org.mockito.ArgumentCaptor.forClass(AdversarialFindingReviewEvent.class);
        verify(events,times(1)).save(saved.capture());
        assertEquals(AdversarialReviewStatus.ADDRESSED,result.reviewStatus());
        assertEquals(version.getId(),result.resolutionBriefVersionId());
        assertEquals(version,saved.getValue().getBriefVersion());
        verify(versioning,times(1)).createAdversarialPatch(eq(project),anyString(),anyMap());
    }

    private AdversarialFindingReviewService service(){return new AdversarialFindingReviewService(
            mock(AdversarialFindingRepository.class),mock(AdversarialFindingReviewEventRepository.class),
            mock(AdversarialRunRepository.class),mock(UserAccountRepository.class),new ObjectMapper(),new AdversarialIntegrityService(),
            mock(BriefVersioningService.class),mock(AdversarialStalenessService.class));}
}
