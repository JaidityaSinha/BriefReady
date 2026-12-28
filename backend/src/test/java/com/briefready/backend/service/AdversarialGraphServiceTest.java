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
    void graphKeepsCompletedAnalystNodeWithoutInventingFindingNodes() {
        UUID projectId = UUID.randomUUID();
        UUID runId = UUID.randomUUID();
        var project = Project.builder().id(projectId).build();
        var run = AdversarialRun.builder().id(runId).project(project).build();
        var execution = AdversarialAnalystExecution.builder().id(UUID.randomUUID()).run(run)
                .analyst("SECURITY").status(AdversarialAnalystStatus.COMPLETED).attempts(1)
                .completedAt(java.time.LocalDateTime.now()).build();
        AdversarialRunRepository runs = mock(AdversarialRunRepository.class);
        AdversarialFindingRepository findings = mock(AdversarialFindingRepository.class);
        AdversarialFindingRelationshipRepository relationships = mock(AdversarialFindingRelationshipRepository.class);
        AdversarialAnalystExecutionRepository analystExecutions = mock(AdversarialAnalystExecutionRepository.class);
        AdversarialFindingReviewEventRepository reviewEvents = mock(AdversarialFindingReviewEventRepository.class);
        when(runs.findByIdAndProjectId(runId, projectId)).thenReturn(Optional.of(run));
        when(findings.findByRunIdOrderByCreatedAtAsc(runId)).thenReturn(List.of());
        when(analystExecutions.findByRunIdOrderByAnalystAsc(runId)).thenReturn(List.of(execution));
        when(relationships.findBySourceFindingRunIdOrTargetFindingRunId(runId, runId)).thenReturn(List.of());
        when(reviewEvents.findByRunIdWithDetailsOrderByCreatedAtAsc(runId)).thenReturn(List.of());

        var graph = new AdversarialGraphService(runs, findings, relationships, analystExecutions, reviewEvents,
                new ObjectMapper()).get(projectId, runId);

        var analystNode = graph.nodes().stream().filter(node -> node.type().equals("ANALYST")).findFirst().orElseThrow();
        assertEquals("COMPLETED", analystNode.data().get("status"));
        assertEquals(0L, analystNode.data().get("findingCount"));
        assertTrue(graph.nodes().stream().noneMatch(node -> node.type().equals("FINDING")));
    }

    @Test
    void graphDoesNotExposeSupportingContext() {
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
        AdversarialAnalystExecutionRepository analystExecutions=mock(AdversarialAnalystExecutionRepository.class);
        AdversarialFindingReviewEventRepository reviewEvents=mock(AdversarialFindingReviewEventRepository.class);
        when(runs.findByIdAndProjectId(runId,projectId)).thenReturn(Optional.of(run));
        when(findings.findByRunIdOrderByCreatedAtAsc(runId)).thenReturn(List.of(finding));
        when(relationships.findBySourceFindingRunIdOrTargetFindingRunId(runId,runId)).thenReturn(List.of());
        when(reviewEvents.findByRunIdWithDetailsOrderByCreatedAtAsc(runId)).thenReturn(List.of());
        var graph=new AdversarialGraphService(runs,findings,relationships,analystExecutions,reviewEvents,
                new ObjectMapper()).get(projectId,runId);

        assertFalse(graph.nodes().stream().anyMatch(node->node.type().equals("EVIDENCE") || node.type().equals("REQUIREMENT")));
        assertTrue(graph.nodes().stream().anyMatch(node->node.type().equals("FINDING")&&node.data().get("reasoning").equals(finding.getFailureScenario())));
        assertFalse(graph.edges().stream().anyMatch(edge->edge.relationshipType().equals("AFFECTS")
                || edge.relationshipType().equals("SUPPORTED_BY")));
        assertTrue(graph.nodes().stream().noneMatch(node->node.data().containsKey("excerpt")
                || node.data().containsKey("description") || node.data().containsKey("originalOutputs")));
        String serializedGraph = new ObjectMapper().valueToTree(graph).toString();
        assertFalse(serializedGraph.contains("Pay safely"));
    }

    @Test
    void graphKeepsHistoricalDecisionsResponsesAndOnlyActualAddressedPatches() {
        UUID projectId=UUID.randomUUID(),runId=UUID.randomUUID(),actorId=UUID.randomUUID();
        var project=Project.builder().id(projectId).build();
        var actor=UserAccount.builder().id(actorId).email("reviewer@example.com")
                .displayName("Reviewer").passwordHash("hash").build();
        var run=AdversarialRun.builder().id(runId).project(project).contextSnapshot("{}").build();
        var accepted=finding(run,"SECURITY","Accepted finding",AdversarialReviewStatus.ACCEPTED);
        var rejected=finding(run,"FAILURE","Rejected finding",AdversarialReviewStatus.REJECTED);
        var addressed=finding(run,"EDGE_CASE","Addressed finding",AdversarialReviewStatus.ADDRESSED);
        var version=BriefVersion.builder().id(UUID.randomUUID()).project(project).versionNumber(3)
                .majorVersion(1).minorVersion(2).changeSummary("Addressed an adversarial finding")
                .snapshot("{\"adversarialPatch\":{\"patchType\":\"ADVERSARIAL_RESOLUTION\"}}")
                .build();
        var firstResponse=reviewEvent(accepted,actor,"ACCEPTED","Valid risk; retain this decision.",null,1);
        var appendedResponse=responseEvent(accepted,actor,"ACCEPTED","A response added after the decision.",2);
        var secondResponse=reviewEvent(accepted,actor,"ACCEPTED","Additional review note.",null,2);
        var rejectedEvent=reviewEvent(rejected,actor,"REJECTED","This scenario is outside scope.",null,3);
        var addressedEvent=reviewEvent(addressed,actor,"ADDRESSED","Add per-project checks.",version,4);
        AdversarialRunRepository runs=mock(AdversarialRunRepository.class);
        AdversarialFindingRepository findings=mock(AdversarialFindingRepository.class);
        AdversarialFindingRelationshipRepository relationships=mock(AdversarialFindingRelationshipRepository.class);
        AdversarialAnalystExecutionRepository analystExecutions=mock(AdversarialAnalystExecutionRepository.class);
        AdversarialFindingReviewEventRepository reviewEvents=mock(AdversarialFindingReviewEventRepository.class);
        when(runs.findByIdAndProjectId(runId,projectId)).thenReturn(Optional.of(run));
        when(findings.findByRunIdOrderByCreatedAtAsc(runId)).thenReturn(List.of(accepted,rejected,addressed));
        when(reviewEvents.findByRunIdWithDetailsOrderByCreatedAtAsc(runId))
                .thenReturn(List.of(firstResponse,appendedResponse,secondResponse,rejectedEvent,addressedEvent));
        when(relationships.findBySourceFindingRunIdOrTargetFindingRunId(runId,runId)).thenReturn(List.of());

        var graph=new AdversarialGraphService(runs,findings,relationships,analystExecutions,reviewEvents,
                new ObjectMapper()).get(projectId,runId);

        assertEquals(4,graph.nodes().stream().filter(node->node.type().equals("DECISION")).count());
        assertEquals(5,graph.nodes().stream().filter(node->node.type().equals("HUMAN_RESPONSE")).count());
        assertEquals(1,graph.nodes().stream().filter(node->node.type().equals("BRIEF_PATCH")).count());
        assertTrue(graph.nodes().stream().filter(node->node.type().equals("HUMAN_RESPONSE"))
                .allMatch(node->Boolean.TRUE.equals(node.data().get("humanAuthored"))));
        assertTrue(graph.nodes().stream().filter(node->node.type().equals("HUMAN_RESPONSE"))
                .anyMatch(node->"Additional review note.".equals(node.data().get("text"))));
        var appendedResponseNode=graph.nodes().stream().filter(node->node.type().equals("HUMAN_RESPONSE"))
                .filter(node->"A response added after the decision.".equals(node.data().get("text")))
                .findFirst().orElseThrow();
        assertTrue(graph.edges().stream().anyMatch(edge->edge.relationshipType().equals("HAS_RESPONSE")
                && edge.target().equals(appendedResponseNode.id())));
        assertTrue(graph.edges().stream().anyMatch(edge->edge.relationshipType().equals("RESPONDED_TO")));
        assertTrue(graph.edges().stream().anyMatch(edge->edge.relationshipType().equals("HAS_RESPONSE")));
        assertTrue(graph.edges().stream().anyMatch(edge->edge.relationshipType().equals("PRODUCED")
                && edge.target().startsWith("brief-version:")));
        var decisionNodes=graph.nodes().stream().filter(node->node.type().equals("DECISION")).toList();
        assertTrue(decisionNodes.stream().filter(node->!"ADDRESSED".equals(node.data().get("status")))
                .allMatch(node->node.data().get("briefVersionId")==null));
    }

    private AdversarialFinding finding(AdversarialRun run,String analyst,String title,AdversarialReviewStatus status) {
        return AdversarialFinding.builder().id(UUID.randomUUID()).run(run).analyst(analyst)
                .analysts("[\""+analyst+"\"]").title(title).failureScenario("Stored failure scenario.")
                .severity("MEDIUM").likelihood("MEDIUM").confidence(.7).priority("MEDIUM")
                .riskBasis("CONDITIONAL").affectedRequirementIds("[]").evidence("[]")
                .assumptions("[]").openQuestions("[]").suggestedMitigation("").originalOutput("[]")
                .reviewStatus(status).build();
    }

    private AdversarialFindingReviewEvent reviewEvent(AdversarialFinding finding,UserAccount actor,
            String status,String response,BriefVersion version,int second) {
        return AdversarialFindingReviewEvent.builder().id(UUID.randomUUID()).finding(finding).actor(actor)
                .eventType("DECISION").status(status).resolution(response).briefVersion(version)
                .createdAt(java.time.LocalDateTime.of(2026,1,1,0,0).plusMinutes(second)).build();
    }

    private AdversarialFindingReviewEvent responseEvent(AdversarialFinding finding,UserAccount actor,
            String status,String response,int second) {
        return AdversarialFindingReviewEvent.builder().id(UUID.randomUUID()).finding(finding).actor(actor)
                .eventType("RESPONSE").status(status).resolution(response)
                .createdAt(java.time.LocalDateTime.of(2026,1,1,0,0).plusMinutes(second).plusSeconds(30)).build();
    }
}
