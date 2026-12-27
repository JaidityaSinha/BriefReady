package com.briefready.backend.service;

import com.briefready.backend.dto.response.AdversarialCorrelationResponseDTO;
import com.briefready.backend.entity.*;
import com.briefready.backend.repository.*;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class AdversarialFindingCorrelationServiceTest {
    @Test
    void duplicateMergeRetainsBothAnalystsOutputsAndEvidence() {
        UUID runId=UUID.randomUUID(),firstId=UUID.randomUUID(),secondId=UUID.randomUUID(),requirementId=UUID.randomUUID();
        var first=finding(runId,firstId,"SECURITY","[\"SECURITY\"]","[\"SECURITY output\"]","[]","[]");
        var second=finding(runId,secondId,"FAILURE","[\"FAILURE\"]","[\"FAILURE output\"]","[\""+requirementId+"\"]","[\"Exact quote\"]");
        var findings=mock(AdversarialFindingRepository.class);
        var relationships=mock(AdversarialFindingRelationshipRepository.class);
        var ai=mock(AiServiceClient.class);
        when(findings.findByRunIdAndMergedIntoFindingIdIsNullOrderByCreatedAtAsc(runId)).thenReturn(List.of(first,second));
        when(ai.correlateAdversarialFindings(any())).thenReturn(new AdversarialCorrelationResponseDTO(List.of(
                new AdversarialCorrelationResponseDTO.Relationship(firstId.toString(),secondId.toString(),"DUPLICATE","Same issue."))));
        var service=new AdversarialFindingCorrelationService(findings,relationships,ai,new ObjectMapper());

        service.correlate(runId);

        assertEquals(firstId,second.getMergedIntoFindingId());
        assertTrue(first.getAnalysts().contains("FAILURE"));
        assertTrue(first.getOriginalOutput().contains("FAILURE output"));
        assertTrue(first.getAffectedRequirementIds().contains(requirementId.toString()));
        assertTrue(first.getEvidence().contains("Exact quote"));
        verify(relationships).save(any(AdversarialFindingRelationship.class));
    }

    private AdversarialFinding finding(UUID runId,UUID id,String analyst,String analysts,String original,
            String requirementIds,String evidence){
        var run=AdversarialRun.builder().id(runId).build();
        return AdversarialFinding.builder().id(id).run(run).analyst(analyst).analysts(analysts).originalOutput(original)
                .aiTempId(analyst+"-1").title("Retry risk").failureScenario("A payment retry may charge twice.")
                .severity("MEDIUM").likelihood("MEDIUM").confidence(.8).priority("MEDIUM").riskBasis("CONDITIONAL")
                .affectedRequirementIds(requirementIds).evidence(evidence).assumptions("[]").openQuestions("[]")
                .suggestedMitigation("Use an idempotency key.").build();
    }
}
