package com.briefready.backend.service;

import com.briefready.backend.dto.request.AdversarialFindingReviewRequest;
import com.briefready.backend.entity.*;
import com.briefready.backend.enums.AdversarialReviewStatus;
import com.briefready.backend.exception.ResourceConflictException;
import com.briefready.backend.repository.*;
import com.briefready.backend.security.AuthenticatedUser;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;
import java.util.Optional;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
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
        when(findings.findByIdAndRunId(findingId,runId)).thenReturn(Optional.of(finding));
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

    private AdversarialFindingReviewService service(){return new AdversarialFindingReviewService(
            mock(AdversarialFindingRepository.class),mock(AdversarialFindingReviewEventRepository.class),
            mock(AdversarialRunRepository.class),mock(UserAccountRepository.class),new ObjectMapper(),new AdversarialIntegrityService(),
            mock(BriefVersioningService.class),mock(AdversarialStalenessService.class));}
}
