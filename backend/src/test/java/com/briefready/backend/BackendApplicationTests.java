package com.briefready.backend;

import com.briefready.backend.entity.Clarification;
import com.briefready.backend.entity.Project;
import com.briefready.backend.entity.Requirement;
import com.briefready.backend.entity.ScopeChange;
import com.briefready.backend.entity.Evidence;
import com.briefready.backend.entity.BriefVersion;
import com.briefready.backend.entity.Decision;
import com.briefready.backend.entity.RequirementRelation;
import com.briefready.backend.entity.ProjectMembership;
import com.briefready.backend.entity.UserAccount;
import com.briefready.backend.dto.response.EvidenceDTO;
import com.briefready.backend.dto.response.ScopeDriftChangeDTO;
import com.briefready.backend.enums.ApprovalStatus;
import com.briefready.backend.enums.ClarificationStatus;
import com.briefready.backend.enums.EvidenceLifecycleStatus;
import com.briefready.backend.enums.RequirementStatus;
import com.briefready.backend.enums.ScopeChangeReviewStatus;
import com.briefready.backend.enums.ScopeChangeType;
import com.briefready.backend.enums.ScopeImpact;
import com.briefready.backend.enums.RelationType;
import com.briefready.backend.enums.ProjectRole;
import com.briefready.backend.repository.BriefVersionRepository;
import com.briefready.backend.repository.DecisionRepository;
import com.briefready.backend.repository.EvidenceRepository;
import com.briefready.backend.repository.ClarificationRepository;
import com.briefready.backend.repository.ProjectRepository;
import com.briefready.backend.repository.ProjectMembershipRepository;
import com.briefready.backend.repository.UserAccountRepository;
import com.briefready.backend.repository.RequirementRelationRepository;
import com.briefready.backend.repository.RequirementRepository;
import com.briefready.backend.repository.ScopeChangeRepository;
import com.briefready.backend.service.ProjectDashboardService;
import com.briefready.backend.service.ProjectDeletionService;
import com.briefready.backend.service.ProjectMutationService;
import com.briefready.backend.service.ProjectReadService;
import com.briefready.backend.service.ScopeChangePersistenceService;
import com.briefready.backend.service.BriefVersioningService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

@SpringBootTest(properties = {
		"spring.datasource.url=jdbc:h2:mem:briefready-test;MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
		"spring.datasource.driver-class-name=org.h2.Driver",
		"spring.datasource.username=sa",
		"spring.datasource.password=",
		"spring.jpa.hibernate.ddl-auto=create-drop",
		"ai.service.base-url=http://localhost:8001",
		"auth.jwt.secret=MDEyMzQ1Njc4OTAxMjM0NTY3ODkwMTIzNDU2Nzg5MDE="
})
class BackendApplicationTests {

	@Autowired
	private ProjectRepository projectRepository;

	@Autowired
	private ProjectMembershipRepository projectMembershipRepository;

	@Autowired
	private UserAccountRepository userAccountRepository;

	@Autowired
	private RequirementRepository requirementRepository;

	@Autowired
	private ClarificationRepository clarificationRepository;

	@Autowired
	private ScopeChangeRepository scopeChangeRepository;

	@Autowired
	private ProjectDashboardService projectDashboardService;

	@Autowired
	private ScopeChangePersistenceService scopeChangePersistenceService;

	@Autowired
	private ProjectMutationService projectMutationService;

	@Autowired
	private BriefVersioningService briefVersioningService;

	@Autowired
	private BriefVersionRepository briefVersionRepository;

	@Autowired
	private EvidenceRepository evidenceRepository;

	@Autowired
	private DecisionRepository decisionRepository;

	@Autowired
	private RequirementRelationRepository relationRepository;

	@Autowired
	private ProjectDeletionService projectDeletionService;

	@Autowired
	private ProjectReadService projectReadService;

	@Test
	void contextLoads() {
	}

	@Test
	void dashboardCountsPersistedProjectRecords() {
		Project project = projectRepository.save(Project.builder()
				.name("Dashboard test")
				.originalRequest("Build a project")
				.build());

		requirementRepository.save(Requirement.builder()
				.project(project)
				.title("Requirement")
				.status(RequirementStatus.INFERRED)
				.approvalStatus(ApprovalStatus.PENDING)
				.build());

		clarificationRepository.save(Clarification.builder()
				.project(project)
				.question("Which platform?")
				.status(ClarificationStatus.OPEN)
				.build());

		scopeChangeRepository.save(ScopeChange.builder()
				.project(project)
				.changeType(ScopeChangeType.NEW)
				.title("Dashboard")
				.description("Add a dashboard.")
				.affectedRequirementIds("[]")
				.impact(ScopeImpact.LOW)
				.newClientRequest("Add a dashboard.")
				.reason("New scope")
				.reviewStatus(ScopeChangeReviewStatus.PENDING)
				.build());

		var item = projectDashboardService.getDashboard().stream()
				.filter(result -> result.getId().equals(project.getId()))
				.findFirst()
				.orElseThrow();

		assertEquals(1L, item.getRequirementCount());
		assertEquals(1L, item.getPendingApprovalCount());
		assertEquals(1L, item.getOpenClarificationCount());
		assertEquals(1L, item.getPendingScopeChangeCount());
	}

	@Test
	void deletingProjectRetainsProjectDataForAuditHistory() {
		Project project = projectRepository.save(Project.builder()
				.name("Project to remove")
				.originalRequest("Build a project")
				.build());
		var owner = userAccountRepository.save(UserAccount.builder()
				.email(UUID.randomUUID() + "@example.com")
				.displayName("Archive Owner")
				.passwordHash("not-used")
				.build());
		projectMembershipRepository.save(ProjectMembership.builder()
				.project(project)
				.user(owner)
				.role(ProjectRole.OWNER)
				.active(true)
				.build());

		Requirement requirement = requirementRepository.save(
				Requirement.builder()
						.project(project)
						.title("Requirement")
						.description("Project requirement")
						.status(RequirementStatus.INFERRED)
						.approvalStatus(ApprovalStatus.PENDING)
						.build());

		Clarification clarification = clarificationRepository.save(
				Clarification.builder()
						.project(project)
						.requirement(requirement)
						.question("Which platform?")
						.status(ClarificationStatus.OPEN)
						.build());

		decisionRepository.save(Decision.builder()
				.project(project)
				.clarification(clarification)
				.decisionText("Use the existing platform.")
				.approvalStatus(ApprovalStatus.PENDING)
				.build());

		ScopeChange scopeChange = scopeChangeRepository.save(
				ScopeChange.builder()
						.project(project)
						.resultingRequirement(requirement)
						.changeType(ScopeChangeType.NEW)
						.title("Scope change")
						.description("Add a new capability.")
						.affectedRequirementIds("[]")
						.impact(ScopeImpact.LOW)
						.newClientRequest("Add a new capability.")
						.reason("Requested by the client")
						.reviewStatus(ScopeChangeReviewStatus.PENDING)
						.build());

		evidenceRepository.save(Evidence.builder()
				.project(project)
				.requirement(requirement)
				.scopeChange(scopeChange)
				.sourceText("Client request")
				.startOffset(0)
				.endOffset(14)
				.build());

		relationRepository.save(RequirementRelation.builder()
				.project(project)
				.sourceNodeId(requirement.getId())
				.sourceNodeType("REQUIREMENT")
				.targetNodeId(clarification.getId())
				.targetNodeType("CLARIFICATION")
				.relationType(RelationType.DERIVED_FROM)
				.reason("Requirement provenance")
				.build());

		briefVersionRepository.save(BriefVersion.builder()
				.project(project)
				.versionNumber(1)
				.majorVersion(1)
				.minorVersion(0)
				.snapshot("{}")
				.changeSummary("Initial brief")
				.build());

		projectDeletionService.deleteProject(project.getId(), owner.getId());

		assertTrue(projectRepository.existsById(project.getId()));
		assertEquals(1, requirementRepository.findByProjectId(project.getId()).size());
		assertEquals(1, clarificationRepository.findByProjectId(project.getId()).size());
		assertEquals(1, decisionRepository.findByProjectId(project.getId()).size());
		assertEquals(1, evidenceRepository.findByProjectId(project.getId()).size());
		assertEquals(1, relationRepository.findByProjectId(project.getId()).size());
		assertEquals(1, briefVersionRepository
				.findByProjectIdOrderByVersionNumberDesc(project.getId()).size());
		assertEquals(1, scopeChangeRepository
				.findByProjectIdOrderByCreatedAtDesc(project.getId()).size());
		assertNotNull(projectRepository.findById(project.getId()).orElseThrow().getDeletedAt());
		assertFalse(projectMembershipRepository
				.findByProjectIdAndUserId(project.getId(), owner.getId()).orElseThrow().isActive());
	}

	@Test
	void modifiedProposalPersistsEvidenceAndCreatesOneVersionPerDecision() {
		Project project = projectRepository.save(Project.builder()
				.name("Scope change integration")
				.originalRequest("Use PayPal payments.")
				.build());

		Requirement requirement = requirementRepository.save(Requirement.builder()
				.project(project)
				.title("PayPal")
				.description("Accept PayPal payments.")
				.approvedTitle("PayPal")
				.approvedDescription("Accept PayPal payments.")
				.status(RequirementStatus.CONFIRMED)
				.approvalStatus(ApprovalStatus.APPROVED)
				.build());

		Evidence originalEvidence = evidenceRepository.save(Evidence.builder()
				.project(project)
				.requirement(requirement)
				.sourceText("PayPal")
				.startOffset(4)
				.endOffset(10)
				.lifecycleStatus(EvidenceLifecycleStatus.ACTIVE)
				.build());

		String initialSnapshot = "{\"projectOverview\":\"Payment site\","
				+ "\"requirements\":[],\"scopeChanges\":[]}";

		briefVersionRepository.save(BriefVersion.builder()
				.project(project)
				.versionNumber(1)
				.majorVersion(1)
				.minorVersion(0)
				.snapshot(initialSnapshot)
				.changeSummary("Initial brief")
				.build());

		String request = "Add Stripe.";

		ScopeDriftChangeDTO proposal = ScopeDriftChangeDTO.builder()
				.tempId("SD1")
				.title("Stripe")
				.changeType("MODIFIED")
				.description("Accept Stripe payments.")
				.affectedRequirementIds(List.of(requirement.getId().toString()))
				.impact("MEDIUM")
				.reason("The client added another payment provider.")
				.evidence(List.of(EvidenceDTO.builder()
						.text("Add Stripe.")
						.startOffset(0)
						.endOffset(11)
						.build()))
				.build();

		var savedProposal = scopeChangePersistenceService.persistPendingChanges(
				project.getId(),
				request,
				List.of(proposal),
				Map.of(requirement.getId(), requirement)
		).get(0);

		var incorporated = scopeChangePersistenceService.applyChange(
				project.getId(),
				savedProposal.getId(),
				false
		);

		Requirement pendingRequirement = requirementRepository
				.findById(requirement.getId()).orElseThrow();

		Evidence pendingEvidence = evidenceRepository
				.findByScopeChangeId(savedProposal.getId()).get(0);

		assertEquals(ScopeChangeReviewStatus.ACCEPTED,
				incorporated.getReviewStatus());

		assertEquals(requirement.getId(),
				incorporated.getResultingRequirementId());

		assertEquals(ApprovalStatus.PENDING,
				pendingRequirement.getApprovalStatus());

		assertEquals("PayPal", pendingRequirement.getApprovedTitle());
		assertEquals("Stripe", pendingRequirement.getTitle());

		assertEquals(EvidenceLifecycleStatus.PENDING_REQUIREMENT_REVIEW,
				pendingEvidence.getLifecycleStatus());

		assertEquals(requirement.getId(),
				pendingEvidence.getRequirement().getId());

		// A proposal awaiting final requirement approval is not a committed version.
		var beforeApproval = projectReadService.getBriefVersion(
				project.getId(), 1
		);

		assertEquals("1.0.0", beforeApproval.getVersionLabel());
		assertEquals(1, briefVersionRepository
				.findByProjectIdOrderByVersionNumberDesc(project.getId()).size());
		assertEquals(0, beforeApproval.getSnapshot().get("scopeChanges").size());

		Evidence retainedOriginal = evidenceRepository
				.findByProjectId(project.getId())
				.stream()
				.filter(item -> item.getId().equals(originalEvidence.getId()))
				.findFirst()
				.orElseThrow();

		assertEquals("PayPal", retainedOriginal.getSourceText());

		assertEquals(EvidenceLifecycleStatus.ACTIVE,
				retainedOriginal.getLifecycleStatus());

		assertEquals(initialSnapshot, briefVersionRepository
				.findByProjectIdAndVersionNumber(project.getId(), 1)
				.orElseThrow()
				.getSnapshot());

		// Final Scope Drift approval commits one minor version: 1.1.0.
		projectMutationService.approveRequirement(
				project.getId(),
				requirement.getId()
		);

		assertEquals(EvidenceLifecycleStatus.ACTIVE,
				evidenceRepository.findByScopeChangeId(savedProposal.getId())
						.get(0).getLifecycleStatus());

		assertEquals(2, briefVersionRepository
				.findByProjectIdOrderByVersionNumberDesc(project.getId())
				.size());

		var afterApproval = projectReadService.getBriefVersion(
				project.getId(), 2
		);

		assertEquals("1.1.0", afterApproval.getVersionLabel());

		assertEquals("ACTIVE",
				afterApproval.getSnapshot().get("scopeChanges").get(0)
						.get("evidence").get(0)
						.get("lifecycleStatus").asString());
	}

	@Test
	void concurrentVersionCreationSerializesAtProjectLevel() {
		Project project = projectRepository.save(Project.builder()
				.name("Concurrent versions")
				.originalRequest("Create a project")
				.build());

		ExecutorService executor = Executors.newFixedThreadPool(4);

		try {
			CompletableFuture<?>[] tasks = new CompletableFuture<?>[4];

			for (int index = 0; index < tasks.length; index++) {
				int versionIndex = index;

				tasks[index] = CompletableFuture.runAsync(
						() -> briefVersioningService.createNextMajorVersion(
								project,
								"Concurrent change " + versionIndex
						),
						executor
				);
			}

			CompletableFuture.allOf(tasks).join();

		} finally {
			executor.shutdownNow();
		}

		List<BriefVersion> versions = briefVersionRepository
				.findByProjectIdOrderByVersionNumberDesc(project.getId());

		assertEquals(4, versions.size());

		assertEquals(
				List.of(4, 3, 2, 1),
				versions.stream()
						.map(BriefVersion::getVersionNumber)
						.toList()
		);

		assertEquals(
				List.of("4.0.0", "3.0.0", "2.0.0", "1.0.0"),
				versions.stream()
						.map(version -> BriefVersioningService.versionLabel(
								version.getMajorVersion(),
								version.getMinorVersion(),
								version.getPatchVersion()
						))
						.toList()
		);

		assertTrue(
				versions.stream()
						.map(BriefVersion::getVersionNumber)
						.distinct()
						.count() == 4
		);

		assertFalse(versions.stream().anyMatch(version ->
				version.getSnapshot().isBlank()));
	}
}
