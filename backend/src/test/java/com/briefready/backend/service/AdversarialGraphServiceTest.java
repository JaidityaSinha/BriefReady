package com.briefready.backend.service;

import com.briefready.backend.entity.*;
import com.briefready.backend.enums.*;
import com.briefready.backend.repository.*;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class AdversarialGraphServiceTest {
    @Test
    void graphSeparatesSourceEvidenceAndAiReasoningForOneRun() {
        UUID projectId=UUID.randomUUID(),runId=UUID.randomUUID(),requirementId=UUID.randomUUID(),findingId=UUID.randomUUID();
        var project=Project.builder().id(projectId).build();
        var run=AdversarialRun.builder().id(runId).project(project).contextSnapshot("{\"requirements\":[{\"id\":\""+requirementId+"\",\"title\":\"Checkout\",\"description\":\"Pay safely\"}]}").build();
        var finding=AdversarialFinding.builder().id(findingId).run(run).analyst("SECURITY").analysts("[\"SECURITY\"]")
                .title("Access check").failureScenario("A user could see another checkout.").severity("HIGH")
                .likelihood("MEDIUM").confidence(.8).priority("HIGH").riskBasis("CONDITIONAL")
                .affectedRequirementIds("[\""+requirementId+"\"]").evidence("[\"Pay safely\"]")
                .assumptions("[]").openQuestions("[]").suggestedMitigation("Check access.")
                .originalOutput("[]").reviewStatus(AdversarialReviewStatus.PENDING).build();
        AdversarialRunRepository runs=mock(AdversarialRunRepository.class);
        AdversarialFindingRepository findings=mock(AdversarialFindingRepository.class);
        AdversarialFindingRelationshipRepository relationships=mock(AdversarialFindingRelationshipRepository.class);
        when(runs.findByIdAndProjectId(runId,projectId)).thenReturn(Optional.of(run));
        when(findings.findByRunIdAndMergedIntoFindingIdIsNullOrderByCreatedAtAsc(runId)).thenReturn(List.of(finding));
        when(relationships.findBySourceFindingRunIdOrTargetFindingRunId(runId,runId)).thenReturn(List.of());
        var graph=new AdversarialGraphService(runs,findings,relationships,new ObjectMapper()).get(projectId,runId);

        assertTrue(graph.nodes().stream().anyMatch(node->node.type().equals("EVIDENCE")&&"SOURCE_EVIDENCE".equals(node.data().get("origin"))));
        assertTrue(graph.nodes().stream().anyMatch(node->node.type().equals("FINDING")&&node.data().get("reasoning").equals(finding.getFailureScenario())));
        assertTrue(graph.edges().stream().anyMatch(edge->edge.relationshipType().equals("AFFECTS")));
        assertTrue(graph.edges().stream().anyMatch(edge->edge.relationshipType().equals("SUPPORTED_BY")));
    }
}
