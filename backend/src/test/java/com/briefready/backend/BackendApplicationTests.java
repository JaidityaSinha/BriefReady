package com.briefready.backend;

import com.briefready.backend.entity.Clarification;
import com.briefready.backend.entity.Project;
import com.briefready.backend.entity.Requirement;
import com.briefready.backend.entity.ScopeChange;
import com.briefready.backend.enums.ApprovalStatus;
import com.briefready.backend.enums.ClarificationStatus;
import com.briefready.backend.enums.RequirementStatus;
import com.briefready.backend.enums.ScopeChangeReviewStatus;
import com.briefready.backend.enums.ScopeChangeType;
import com.briefready.backend.enums.ScopeImpact;
import com.briefready.backend.repository.ClarificationRepository;
import com.briefready.backend.repository.ProjectRepository;
import com.briefready.backend.repository.RequirementRepository;
import com.briefready.backend.repository.ScopeChangeRepository;
import com.briefready.backend.service.ProjectDashboardService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import static org.junit.jupiter.api.Assertions.assertEquals;

@SpringBootTest(properties = {
		"spring.datasource.url=jdbc:h2:mem:briefready-test;MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
		"spring.datasource.driver-class-name=org.h2.Driver",
		"spring.datasource.username=sa",
		"spring.datasource.password=",
		"spring.jpa.hibernate.ddl-auto=create-drop"
})
class BackendApplicationTests {

	@Autowired
	private ProjectRepository projectRepository;

	@Autowired
	private RequirementRepository requirementRepository;

	@Autowired
	private ClarificationRepository clarificationRepository;

	@Autowired
	private ScopeChangeRepository scopeChangeRepository;

	@Autowired
	private ProjectDashboardService projectDashboardService;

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
}
