package com.briefready.backend.controller;

import com.briefready.backend.entity.Project;
import com.briefready.backend.entity.ProjectMembership;
import com.briefready.backend.entity.Requirement;
import com.briefready.backend.entity.UserAccount;
import com.briefready.backend.enums.ApprovalStatus;
import com.briefready.backend.enums.ProjectRole;
import com.briefready.backend.enums.RequirementStatus;
import com.briefready.backend.repository.ProjectMembershipRepository;
import com.briefready.backend.repository.ProjectRepository;
import com.briefready.backend.repository.RequirementRepository;
import com.briefready.backend.repository.UserAccountRepository;
import tools.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:briefready-rbac-test;MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "ai.service.base-url=http://localhost:8001",
        "auth.jwt.secret=MDEyMzQ1Njc4OTAxMjM0NTY3ODkwMTIzNDU2Nzg5MDE="
})
@AutoConfigureMockMvc
class ProjectAuthorizationIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private ProjectRepository projectRepository;

    @Autowired
    private UserAccountRepository userRepository;

    @Autowired
    private ProjectMembershipRepository membershipRepository;

    @Autowired
    private RequirementRepository requirementRepository;

    @Test
    void projectReadsAndListsAreLimitedToActiveMemberships() throws Exception {
        String ownerToken = register("owner-" + UUID.randomUUID() + "@example.com");
        String outsiderToken = register("outsider-" + UUID.randomUUID() + "@example.com");
        Project project = createProject("Private project");
        addMember(project, userFromToken(ownerToken), ProjectRole.OWNER);

        mockMvc.perform(get("/api/v1/projects")
                        .header("Authorization", "Bearer " + outsiderToken))
                .andExpect(status().isOk())
                .andExpect(content().json("[]"));
        mockMvc.perform(get("/api/v1/projects/" + project.getId())
                        .header("Authorization", "Bearer " + outsiderToken))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/v1/projects/" + project.getId())
                        .header("Authorization", "Bearer " + ownerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(project.getId().toString()));
    }

    @Test
    void projectApiRequiresAnAuthenticatedAccount() throws Exception {
        mockMvc.perform(get("/api/v1/projects"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void viewerCanReadButCannotWriteAndDeveloperCannotApprove()
            throws Exception {
        String ownerToken = register("owner-" + UUID.randomUUID() + "@example.com");
        String developerToken = register("developer-" + UUID.randomUUID() + "@example.com");
        String managerToken = register("manager-" + UUID.randomUUID() + "@example.com");
        String viewerToken = register("viewer-" + UUID.randomUUID() + "@example.com");
        Project project = createProject("Role test");
        addMember(project, userFromToken(ownerToken), ProjectRole.OWNER);
        addMember(project, userFromToken(developerToken), ProjectRole.DEVELOPER);
        addMember(project, userFromToken(managerToken), ProjectRole.PROJECT_MANAGER);
        addMember(project, userFromToken(viewerToken), ProjectRole.VIEWER);

        mockMvc.perform(get("/api/v1/projects/" + project.getId() + "/requirements")
                        .header("Authorization", "Bearer " + viewerToken))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/v1/projects/" + project.getId() + "/requirements")
                        .header("Authorization", "Bearer " + viewerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Blocked\",\"description\":\"Read only\"}"))
                .andExpect(status().isForbidden());

        String created = mockMvc.perform(post(
                                "/api/v1/projects/" + project.getId() + "/requirements")
                        .header("Authorization", "Bearer " + developerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Developer requirement\",\"description\":\"Editable\"}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        UUID requirementId = UUID.fromString(
                objectMapper.readTree(created).get("id").asText());
        mockMvc.perform(post("/api/v1/projects/" + project.getId()
                        + "/requirements/" + requirementId + "/approve")
                        .header("Authorization", "Bearer " + developerToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/v1/projects/" + project.getId()
                        + "/requirements/" + requirementId + "/approve")
                        .header("Authorization", "Bearer " + managerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.approvalStatus").value("APPROVED"));
    }

    @Test
    void developerEditsApprovedRequirementAsPendingProposal() throws Exception {
        String ownerToken = register("owner-" + UUID.randomUUID() + "@example.com");
        String developerToken = register("developer-" + UUID.randomUUID() + "@example.com");
        Project project = createProject("Proposal test");
        addMember(project, userFromToken(ownerToken), ProjectRole.OWNER);
        addMember(project, userFromToken(developerToken), ProjectRole.DEVELOPER);
        Requirement requirement = requirementRepository.save(Requirement.builder()
                .project(project)
                .title("Current approved title")
                .description("Current approved description")
                .approvedTitle("Current approved title")
                .approvedDescription("Current approved description")
                .approvalStatus(ApprovalStatus.APPROVED)
                .status(RequirementStatus.CONFIRMED)
                .active(true)
                .build());

        String updated = mockMvc.perform(put("/api/v1/projects/" + project.getId()
                        + "/requirements/" + requirement.getId())
                        .header("Authorization", "Bearer " + developerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Proposed title\",\"description\":\"Proposed description\",\"expectedVersionNumber\":0}"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertEquals("PENDING", objectMapper.readTree(updated)
                .get("approvalStatus").asString());
        assertEquals("Current approved title", objectMapper.readTree(updated)
                .get("approvedTitle").asString());
    }

    @Test
    void onlyManagersCanResolveScopeDriftClassification() throws Exception {
        String ownerToken = register("scope-owner-" + UUID.randomUUID() + "@example.com");
        String developerToken = register("scope-dev-" + UUID.randomUUID() + "@example.com");
        String managerToken = register("scope-manager-" + UUID.randomUUID() + "@example.com");
        Project project = createProject("Scope clarification permissions");
        addMember(project, userFromToken(ownerToken), ProjectRole.OWNER);
        addMember(project, userFromToken(developerToken), ProjectRole.DEVELOPER);
        addMember(project, userFromToken(managerToken), ProjectRole.PROJECT_MANAGER);
        UUID changeId = UUID.randomUUID();
        String route = "/api/v1/projects/" + project.getId()
                + "/scope-drift/changes/" + changeId + "/classification";
        String request = "{\"changeType\":\"NEW\",\"affectedRequirementIds\":[]}";

        mockMvc.perform(put(route).header("Authorization", "Bearer " + developerToken)
                        .contentType(MediaType.APPLICATION_JSON).content(request))
                .andExpect(status().isForbidden());
        mockMvc.perform(put(route).header("Authorization", "Bearer " + managerToken)
                        .contentType(MediaType.APPLICATION_JSON).content(request))
                .andExpect(status().isNotFound());
    }

    private String register(String email) throws Exception {
        String response = mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "email", email,
                                "password", "correct horse battery staple",
                                "displayName", "Test user"
                        ))))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(response).get("accessToken").asText();
    }

    private UserAccount userFromToken(String token)
            throws Exception {
        String response = mockMvc.perform(get("/api/v1/auth/me")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        UUID userId = UUID.fromString(
                objectMapper.readTree(response).get("id").asText());
        return userRepository.findById(userId).orElseThrow();
    }

    private Project createProject(String name) {
        return projectRepository.save(Project.builder()
                .name(name)
                .originalRequest("Original project request")
                .build());
    }

    private void addMember(
            Project project,
            UserAccount user,
            ProjectRole role) {
        membershipRepository.save(ProjectMembership.builder()
                .project(project)
                .user(user)
                .role(role)
                .active(true)
                .build());
    }
}
