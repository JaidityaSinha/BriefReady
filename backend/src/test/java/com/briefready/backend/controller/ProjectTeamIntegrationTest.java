package com.briefready.backend.controller;

import com.briefready.backend.util.UtcDateTime;

import com.briefready.backend.entity.Project;
import com.briefready.backend.entity.ProjectMembership;
import com.briefready.backend.entity.BriefVersion;
import com.briefready.backend.entity.Clarification;
import com.briefready.backend.entity.Requirement;
import com.briefready.backend.entity.UserAccount;
import com.briefready.backend.enums.ProjectRole;
import com.briefready.backend.enums.ApprovalStatus;
import com.briefready.backend.enums.ClarificationStatus;
import com.briefready.backend.enums.RequirementStatus;
import com.briefready.backend.exception.InvitationDeliveryException;
import com.briefready.backend.repository.ProjectAuditEventRepository;
import com.briefready.backend.repository.ClarificationRepository;
import com.briefready.backend.repository.ProjectInvitationRepository;
import com.briefready.backend.repository.ProjectMembershipRepository;
import com.briefready.backend.repository.ProjectRepository;
import com.briefready.backend.repository.BriefVersionRepository;
import com.briefready.backend.repository.RequirementRepository;
import com.briefready.backend.repository.OwnershipTransferRepository;
import com.briefready.backend.repository.UserAccountRepository;
import com.briefready.backend.service.InvitationEmailService;
import tools.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:briefready-team-test;MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "ai.service.base-url=http://localhost:8001",
        "auth.jwt.secret=MDEyMzQ1Njc4OTAxMjM0NTY3ODkwMTIzNDU2Nzg5MDE="
})
@AutoConfigureMockMvc
class ProjectTeamIntegrationTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper mapper;
    @Autowired ProjectRepository projects;
    @Autowired BriefVersionRepository briefVersions;
    @Autowired RequirementRepository requirements;
    @Autowired ClarificationRepository clarifications;
    @Autowired UserAccountRepository users;
    @Autowired ProjectMembershipRepository memberships;
    @Autowired ProjectInvitationRepository invitations;
    @Autowired OwnershipTransferRepository transfers;
    @Autowired ProjectAuditEventRepository audit;
    @MockitoBean InvitationEmailService invitationEmail;

    @Test
    void invitationIsHashedEmailBoundSingleUseAndAudited() throws Exception {
        String ownerToken = register(email("owner"));
        String invitedEmail = email("dev");
        Project project = createProject();
        add(project, user(ownerToken), ProjectRole.OWNER);
        String body = mvc.perform(post(team(project, "/invitations"))
                        .header("Authorization", bearer(ownerToken)).contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsString(Map.of("email", invitedEmail, "role", "DEVELOPER"))))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        var response = mapper.readTree(body);
        ArgumentCaptor<String> invitationLink = ArgumentCaptor.forClass(String.class);
        verify(invitationEmail).sendInvitation(eq(invitedEmail), eq("Team test"), eq("Team tester"),
                eq(ProjectRole.DEVELOPER), any(), invitationLink.capture());
        String rawToken = URLDecoder.decode(invitationLink.getValue().split("token=")[1], StandardCharsets.UTF_8);
        UUID inviteId = UUID.fromString(response.get("id").asString());
        assertFalse(response.has("acceptanceUrl"));
        assertNotEquals(rawToken, invitations.findById(inviteId).orElseThrow().getTokenHash());
        String wrongUser = register(email("wrong"));
        mvc.perform(post("/api/v1/team/invitations/accept").header("Authorization", bearer(wrongUser))
                        .contentType(MediaType.APPLICATION_JSON).content(mapper.writeValueAsString(Map.of("token", rawToken))))
                .andExpect(status().isForbidden());
        String invitedUser = register(invitedEmail);
        mvc.perform(post("/api/v1/team/invitations/accept").header("Authorization", bearer(invitedUser))
                        .contentType(MediaType.APPLICATION_JSON).content(mapper.writeValueAsString(Map.of("token", rawToken))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.accepted").value(true));
        assertEquals(ProjectRole.DEVELOPER, memberships.findByProjectIdAndUserIdAndActiveTrue(project.getId(), user(invitedUser).getId()).orElseThrow().getRole());
        mvc.perform(post("/api/v1/team/invitations/accept").header("Authorization", bearer(invitedUser))
                        .contentType(MediaType.APPLICATION_JSON).content(mapper.writeValueAsString(Map.of("token", rawToken))))
                .andExpect(status().isConflict());
        assertEquals(1, audit.findByProjectIdOrderByCreatedAtDesc(project.getId()).size() - 1);
    }

    @Test
    void registeredRecipientCanSeeAndAcceptInvitationFromInbox() throws Exception {
        String ownerToken = register(email("owner"));
        String invitedEmail = email("registered");
        String recipientToken = register(invitedEmail);
        Project project = createProject();
        add(project, user(ownerToken), ProjectRole.OWNER);
        Requirement sharedRequirement = requirements.save(Requirement.builder()
                .project(project).title("Shared requirement").description("One canonical record")
                .status(RequirementStatus.INFERRED).approvalStatus(ApprovalStatus.PENDING).build());
        briefVersions.save(BriefVersion.builder().project(project).versionNumber(1).majorVersion(1)
                .minorVersion(0).snapshot("{}").changeSummary("Initial shared version").build());
        String body = mvc.perform(post(team(project, "/invitations"))
                        .header("Authorization", bearer(ownerToken)).contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsString(Map.of("email", invitedEmail, "role", "VIEWER"))))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        UUID invitationId = UUID.fromString(mapper.readTree(body).get("id").asString());

        mvc.perform(get("/api/v1/team/invitations/received").header("Authorization", bearer(recipientToken)))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].projectName").value("Team test"))
                .andExpect(jsonPath("$[0].invitedBy").value("Team tester"))
                .andExpect(jsonPath("$[0].role").value("VIEWER"))
                .andExpect(jsonPath("$[0].status").value("PENDING"));
        mvc.perform(post("/api/v1/team/invitations/" + invitationId + "/accept")
                        .header("Authorization", bearer(recipientToken)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.successful").value(true));
        assertEquals(ProjectRole.VIEWER, memberships.findByProjectIdAndUserIdAndActiveTrue(
                project.getId(), user(recipientToken).getId()).orElseThrow().getRole());
        mvc.perform(get("/api/v1/projects/" + project.getId())
                        .header("Authorization", bearer(recipientToken)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.id").value(project.getId().toString()));
        mvc.perform(get("/api/v1/projects/" + project.getId() + "/requirements")
                        .header("Authorization", bearer(recipientToken)))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].id").value(sharedRequirement.getId().toString()));
        mvc.perform(get("/api/v1/projects/" + project.getId() + "/versions")
                        .header("Authorization", bearer(recipientToken)))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].versionNumber").value(1));
    }

    @Test
    void deletingProjectRevokesAccessButRetainsHistoryAndRelatedRecords() throws Exception {
        String ownerToken = register(email("delete-owner"));
        String viewerToken = register(email("delete-viewer"));
        String inviteeEmail = email("delete-invitee");
        Project project = createProject();
        add(project, user(ownerToken), ProjectRole.OWNER);
        add(project, user(viewerToken), ProjectRole.VIEWER);
        Requirement requirement = requirements.save(Requirement.builder().project(project)
                .title("Retained requirement").description("Audit history")
                .status(RequirementStatus.INFERRED).approvalStatus(ApprovalStatus.PENDING).build());
        briefVersions.save(BriefVersion.builder().project(project).versionNumber(1).majorVersion(1)
                .minorVersion(0).snapshot("{}").changeSummary("Retained brief version").build());
        String invitationBody = mvc.perform(post(team(project, "/invitations"))
                        .header("Authorization", bearer(ownerToken)).contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsString(Map.of("email", inviteeEmail, "role", "VIEWER"))))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        UUID invitationId = UUID.fromString(mapper.readTree(invitationBody).get("id").asString());
        String transferBody = mvc.perform(post(team(project, "/ownership-transfers"))
                        .header("Authorization", bearer(ownerToken)).contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsString(Map.of("userId", user(viewerToken).getId().toString()))))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        UUID transferId = UUID.fromString(mapper.readTree(transferBody).get("id").asString());

        mvc.perform(delete("/api/v1/projects/" + project.getId())
                        .header("Authorization", bearer(viewerToken)))
                .andExpect(status().isForbidden());
        mvc.perform(delete("/api/v1/projects/" + project.getId())
                        .header("Authorization", bearer(ownerToken)))
                .andExpect(status().isNoContent());

        assertTrue(projects.findById(project.getId()).orElseThrow().getDeletedAt() != null);
        assertEquals(1, requirements.findByProjectId(project.getId()).size());
        assertEquals(requirement.getId(), requirements.findByProjectId(project.getId()).getFirst().getId());
        assertEquals(1, briefVersions.findByProjectIdOrderByVersionNumberDesc(project.getId()).size());
        assertFalse(memberships.findByProjectIdAndUserId(project.getId(), user(ownerToken).getId())
                .orElseThrow().isActive());
        assertFalse(memberships.findByProjectIdAndUserId(project.getId(), user(viewerToken).getId())
                .orElseThrow().isActive());
        assertEquals("REVOKED", invitations.findById(invitationId).orElseThrow().getStatus().name());
        assertEquals("REVOKED", transfers.findById(transferId).orElseThrow().getStatus().name());
        assertTrue(audit.findByProjectIdOrderByCreatedAtDesc(project.getId()).stream()
                .anyMatch(event -> event.getEventType().equals("PROJECT_DELETED")));

        mvc.perform(get("/api/v1/projects").header("Authorization", bearer(viewerToken)))
                .andExpect(status().isOk())
                .andExpect(result -> assertFalse(result.getResponse().getContentAsString()
                        .contains(project.getId().toString())));
        mvc.perform(get("/api/v1/projects/" + project.getId())
                        .header("Authorization", bearer(ownerToken)))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/projects/" + project.getId() + "/requirements")
                        .header("Authorization", bearer(viewerToken)))
                .andExpect(status().isNotFound());
    }

    @Test
    void roleChangesApplyToAnAlreadyAuthenticatedMember() throws Exception {
        String ownerToken = register(email("role-owner"));
        String developerToken = register(email("role-developer"));
        Project project = createProject();
        add(project, user(ownerToken), ProjectRole.OWNER);
        add(project, user(developerToken), ProjectRole.DEVELOPER);

        mvc.perform(put(team(project, "/members/" + user(developerToken).getId() + "/role"))
                        .header("Authorization", bearer(ownerToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsString(Map.of("role", "VIEWER"))))
                .andExpect(status().isOk());
        mvc.perform(get("/api/v1/projects/" + project.getId() + "/requirements")
                        .header("Authorization", bearer(developerToken)))
                .andExpect(status().isOk());
        mvc.perform(post("/api/v1/projects/" + project.getId() + "/requirements")
                        .header("Authorization", bearer(developerToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsString(Map.of("title", "Not allowed"))))
                .andExpect(status().isForbidden());

        mvc.perform(put(team(project, "/members/" + user(developerToken).getId() + "/role"))
                        .header("Authorization", bearer(ownerToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsString(Map.of("role", "DEVELOPER"))))
                .andExpect(status().isOk());
        mvc.perform(post("/api/v1/projects/" + project.getId() + "/requirements")
                        .header("Authorization", bearer(developerToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsString(Map.of("title", "Allowed again"))))
                .andExpect(status().isCreated());
    }

    @Test
    void staleRequirementAndClarificationEditsCannotOverwriteNewerVersions() throws Exception {
        String ownerToken = register(email("stale-owner"));
        Project project = createProject();
        add(project, user(ownerToken), ProjectRole.OWNER);
        String requirementBody = mvc.perform(post("/api/v1/projects/" + project.getId() + "/requirements")
                        .header("Authorization", bearer(ownerToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsString(Map.of("title", "Original"))))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        UUID requirementId = UUID.fromString(mapper.readTree(requirementBody).get("id").asString());
        mvc.perform(put("/api/v1/projects/" + project.getId() + "/requirements/" + requirementId)
                        .header("Authorization", bearer(ownerToken)).contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsString(Map.of("title", "First edit", "expectedVersionNumber", 1))))
                .andExpect(status().isOk());
        mvc.perform(put("/api/v1/projects/" + project.getId() + "/requirements/" + requirementId)
                        .header("Authorization", bearer(ownerToken)).contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsString(Map.of("title", "Stale edit", "expectedVersionNumber", 1))))
                .andExpect(status().isConflict());
        assertEquals("First edit", requirements.findById(requirementId).orElseThrow().getTitle());

        var clarification = clarifications.save(Clarification.builder()
                .project(project).question("Which provider?").status(ClarificationStatus.OPEN)
                .build());
        mvc.perform(put("/api/v1/projects/" + project.getId() + "/clarifications/" + clarification.getId() + "/answer")
                        .header("Authorization", bearer(ownerToken)).contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsString(Map.of("answer", "Provider A", "expectedVersionNumber", 2))))
                .andExpect(status().isOk());
        mvc.perform(put("/api/v1/projects/" + project.getId() + "/clarifications/" + clarification.getId() + "/answer")
                        .header("Authorization", bearer(ownerToken)).contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsString(Map.of("answer", "Provider B", "expectedVersionNumber", 2))))
                .andExpect(status().isConflict());
        assertEquals("Provider A", clarifications.findById(clarification.getId()).orElseThrow().getAnswer());
    }

    @Test
    void rejectionIsRecipientBoundAndDoesNotCreateMembership() throws Exception {
        String ownerToken = register(email("owner"));
        String invitedEmail = email("decline");
        String recipientToken = register(invitedEmail);
        String otherToken = register(email("other"));
        Project project = createProject();
        add(project, user(ownerToken), ProjectRole.OWNER);
        String body = mvc.perform(post(team(project, "/invitations"))
                        .header("Authorization", bearer(ownerToken)).contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsString(Map.of("email", invitedEmail, "role", "DEVELOPER"))))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        UUID invitationId = UUID.fromString(mapper.readTree(body).get("id").asString());

        mvc.perform(post("/api/v1/team/invitations/" + invitationId + "/reject")
                        .header("Authorization", bearer(otherToken)))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/v1/team/invitations/" + invitationId + "/reject")
                        .header("Authorization", bearer(recipientToken)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.successful").value(true));
        assertEquals("REJECTED", invitations.findById(invitationId).orElseThrow().getStatus().name());
        assertTrue(memberships.findByProjectIdAndUserId(project.getId(), user(recipientToken).getId()).isEmpty());
    }

    @Test
    void emailFailureRollsBackInvitationAndAuditEvent() throws Exception {
        String ownerToken = register(email("owner"));
        Project project = createProject();
        add(project, user(ownerToken), ProjectRole.OWNER);
        doThrow(new InvitationDeliveryException("SMTP unavailable")).when(invitationEmail)
                .sendInvitation(anyString(), anyString(), anyString(), any(), any(), anyString());

        mvc.perform(post(team(project, "/invitations"))
                        .header("Authorization", bearer(ownerToken)).contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsString(Map.of("email", email("failure"), "role", "VIEWER"))))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.error").value("INVITATION_EMAIL_UNAVAILABLE"));
        assertTrue(invitations.findByProjectIdOrderByCreatedAtDesc(project.getId()).isEmpty());
        assertTrue(audit.findByProjectIdOrderByCreatedAtDesc(project.getId()).isEmpty());
    }

    @Test
    void duplicatePendingInvitationIsRejected() throws Exception {
        String ownerToken = register(email("owner"));
        Project project = createProject();
        add(project, user(ownerToken), ProjectRole.OWNER);
        String invite = mapper.writeValueAsString(Map.of("email", email("duplicate"), "role", "VIEWER"));
        mvc.perform(post(team(project, "/invitations")).header("Authorization", bearer(ownerToken))
                        .contentType(MediaType.APPLICATION_JSON).content(invite))
                .andExpect(status().isCreated());
        mvc.perform(post(team(project, "/invitations")).header("Authorization", bearer(ownerToken))
                        .contentType(MediaType.APPLICATION_JSON).content(invite))
                .andExpect(status().isConflict());
        assertEquals(1, invitations.findByProjectIdOrderByCreatedAtDesc(project.getId()).size());
    }

    @Test
    void resendReplacesTheTokenAndOldLinkStopsWorking() throws Exception {
        String ownerToken = register(email("owner"));
        String invitedEmail = email("resend");
        String recipientToken = register(invitedEmail);
        Project project = createProject();
        add(project, user(ownerToken), ProjectRole.OWNER);
        String body = mvc.perform(post(team(project, "/invitations"))
                        .header("Authorization", bearer(ownerToken)).contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsString(Map.of("email", invitedEmail, "role", "VIEWER"))))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        UUID invitationId = UUID.fromString(mapper.readTree(body).get("id").asString());
        var oldInvitation = invitations.findById(invitationId).orElseThrow();
        String oldHash = oldInvitation.getTokenHash();
        var oldExpiry = oldInvitation.getExpiresAt();

        String resendBody = mvc.perform(post(team(project, "/invitations/" + invitationId + "/resend"))
                        .header("Authorization", bearer(ownerToken)))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertFalse(mapper.readTree(resendBody).has("acceptanceUrl"));
        var resentInvitation = invitations.findById(invitationId).orElseThrow();
        assertNotEquals(oldHash, resentInvitation.getTokenHash());
        assertTrue(resentInvitation.getExpiresAt().isAfter(oldExpiry));

        ArgumentCaptor<String> invitationLinks = ArgumentCaptor.forClass(String.class);
        verify(invitationEmail, times(2)).sendInvitation(eq(invitedEmail), eq("Team test"), eq("Team tester"),
                eq(ProjectRole.VIEWER), any(), invitationLinks.capture());
        String oldToken = invitationLinks.getAllValues().get(0).split("token=")[1];
        String newToken = invitationLinks.getAllValues().get(1).split("token=")[1];
        mvc.perform(post("/api/v1/team/invitations/accept").header("Authorization", bearer(recipientToken))
                        .contentType(MediaType.APPLICATION_JSON).content(mapper.writeValueAsString(Map.of("token", oldToken))))
                .andExpect(status().isNotFound());
        mvc.perform(post("/api/v1/team/invitations/accept").header("Authorization", bearer(recipientToken))
                        .contentType(MediaType.APPLICATION_JSON).content(mapper.writeValueAsString(Map.of("token", newToken))))
                .andExpect(status().isOk());
    }

    @Test
    void invalidTokenAndRevokedInvitationCannotBeAccepted() throws Exception {
        String ownerToken = register(email("owner"));
        String invitedEmail = email("revoke");
        String recipientToken = register(invitedEmail);
        Project project = createProject();
        add(project, user(ownerToken), ProjectRole.OWNER);
        String body = mvc.perform(post(team(project, "/invitations"))
                        .header("Authorization", bearer(ownerToken)).contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsString(Map.of("email", invitedEmail, "role", "DEVELOPER"))))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        UUID invitationId = UUID.fromString(mapper.readTree(body).get("id").asString());
        ArgumentCaptor<String> invitationLink = ArgumentCaptor.forClass(String.class);
        verify(invitationEmail).sendInvitation(anyString(), anyString(), anyString(), any(), any(), invitationLink.capture());
        String token = invitationLink.getValue().split("token=")[1];

        mvc.perform(post("/api/v1/team/invitations/accept").header("Authorization", bearer(recipientToken))
                        .contentType(MediaType.APPLICATION_JSON).content(mapper.writeValueAsString(Map.of("token", "invalid-token"))))
                .andExpect(status().isNotFound());
        mvc.perform(post(team(project, "/invitations/" + invitationId + "/revoke"))
                        .header("Authorization", bearer(ownerToken)))
                .andExpect(status().isNoContent());
        mvc.perform(post("/api/v1/team/invitations/accept").header("Authorization", bearer(recipientToken))
                        .contentType(MediaType.APPLICATION_JSON).content(mapper.writeValueAsString(Map.of("token", token))))
                .andExpect(status().isConflict());
        mvc.perform(get("/api/v1/team/invitations/received").header("Authorization", bearer(recipientToken)))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].status").value("REVOKED"));
    }

    @Test
    void membersCannotManageInvitationsInAnotherProject() throws Exception {
        String firstOwner = register(email("first-owner"));
        String secondOwner = register(email("second-owner"));
        Project firstProject = createProject();
        Project secondProject = createProject();
        add(firstProject, user(firstOwner), ProjectRole.OWNER);
        add(secondProject, user(secondOwner), ProjectRole.OWNER);

        mvc.perform(get(team(secondProject, "/invitations")).header("Authorization", bearer(firstOwner)))
                .andExpect(status().isNotFound());
        mvc.perform(post(team(secondProject, "/invitations"))
                        .header("Authorization", bearer(firstOwner)).contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsString(Map.of("email", email("cross-project"), "role", "VIEWER"))))
                .andExpect(status().isNotFound());
    }

    @Test
    void managerCannotInviteOrManageManagersAndRemovalRevokesAccess() throws Exception {
        String ownerToken = register(email("owner"));
        String managerToken = register(email("manager"));
        String developerToken = register(email("developer"));
        String viewerToken = register(email("viewer"));
        Project project = createProject();
        add(project, user(ownerToken), ProjectRole.OWNER);
        add(project, user(managerToken), ProjectRole.PROJECT_MANAGER);
        add(project, user(developerToken), ProjectRole.DEVELOPER);
        add(project, user(viewerToken), ProjectRole.VIEWER);
        mvc.perform(post(team(project, "/invitations")).header("Authorization", bearer(developerToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsString(Map.of("email", email("blocked-developer"), "role", "VIEWER"))))
                .andExpect(status().isForbidden());
        mvc.perform(post(team(project, "/invitations")).header("Authorization", bearer(viewerToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsString(Map.of("email", email("blocked-viewer"), "role", "VIEWER"))))
                .andExpect(status().isForbidden());
        mvc.perform(post(team(project, "/invitations")).header("Authorization", bearer(managerToken))
                        .contentType(MediaType.APPLICATION_JSON).content(mapper.writeValueAsString(Map.of("email", email("newmanager"), "role", "PROJECT_MANAGER"))))
                .andExpect(status().isForbidden());
        mvc.perform(put(team(project, "/members/" + user(ownerToken).getId() + "/role"))
                        .header("Authorization", bearer(managerToken)).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"role\":\"VIEWER\"}"))
                .andExpect(status().isForbidden());
        mvc.perform(delete(team(project, "/members/" + user(developerToken).getId()))
                        .header("Authorization", bearer(managerToken)))
                .andExpect(status().isNoContent());
        mvc.perform(get("/api/v1/projects/" + project.getId()).header("Authorization", bearer(developerToken)))
                .andExpect(status().isNotFound());
        assertFalse(memberships.findByProjectIdAndUserId(project.getId(), user(developerToken).getId()).orElseThrow().isActive());
    }

    @Test
    void transferNeedsRecipientAcceptanceAndFormerOwnerCanLeave() throws Exception {
        String ownerToken = register(email("owner"));
        String targetToken = register(email("target"));
        Project project = createProject();
        add(project, user(ownerToken), ProjectRole.OWNER);
        add(project, user(targetToken), ProjectRole.DEVELOPER);
        String body = mvc.perform(post(team(project, "/ownership-transfers"))
                        .header("Authorization", bearer(ownerToken)).contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsString(Map.of("userId", user(targetToken).getId().toString()))))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        var response = mapper.readTree(body);
        String rawToken = response.get("acceptanceUrl").asString().split("token=")[1];
        UUID transferId = UUID.fromString(response.get("id").asString());
        assertNotEquals(rawToken, transfers.findById(transferId).orElseThrow().getTokenHash());
        mvc.perform(post("/api/v1/team/ownership-transfers/accept").header("Authorization", bearer(targetToken))
                        .contentType(MediaType.APPLICATION_JSON).content(mapper.writeValueAsString(Map.of("token", rawToken))))
                .andExpect(status().isOk());
        assertEquals(ProjectRole.PROJECT_MANAGER, memberships.findByProjectIdAndUserIdAndActiveTrue(project.getId(), user(ownerToken).getId()).orElseThrow().getRole());
        assertEquals(ProjectRole.OWNER, memberships.findByProjectIdAndUserIdAndActiveTrue(project.getId(), user(targetToken).getId()).orElseThrow().getRole());
        assertEquals(1, memberships.findByProjectIdAndActiveTrueOrderByJoinedAtAsc(project.getId()).stream().filter(m -> m.getRole() == ProjectRole.OWNER).count());
        mvc.perform(post(team(project, "/leave")).header("Authorization", bearer(ownerToken)))
                .andExpect(status().isNoContent());
        assertFalse(memberships.findByProjectIdAndUserId(project.getId(), user(ownerToken).getId()).orElseThrow().isActive());
    }

    @Test
    void expiredInvitationIsPersistedAndOwnerCannotLeaveBeforeTransfer() throws Exception {
        String ownerToken = register(email("owner"));
        Project project = createProject();
        add(project, user(ownerToken), ProjectRole.OWNER);
        mvc.perform(post(team(project, "/leave")).header("Authorization", bearer(ownerToken)))
                .andExpect(status().isConflict());
        String body = mvc.perform(post(team(project, "/invitations"))
                        .header("Authorization", bearer(ownerToken)).contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsString(Map.of("email", email("dev"), "role", "DEVELOPER"))))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        var response = mapper.readTree(body);
        ArgumentCaptor<String> invitationLink = ArgumentCaptor.forClass(String.class);
        verify(invitationEmail).sendInvitation(anyString(), anyString(), anyString(), any(), any(), invitationLink.capture());
        String rawToken = invitationLink.getValue().split("token=")[1];
        var invitation = invitations.findById(UUID.fromString(response.get("id").asString())).orElseThrow();
        assertFalse(response.has("acceptanceUrl"));
        invitation.setExpiresAt(UtcDateTime.now().minusSeconds(1));
        invitations.saveAndFlush(invitation);
        String invitee = register(invitation.getEmail());
        mvc.perform(post("/api/v1/team/invitations/accept").header("Authorization", bearer(invitee))
                        .contentType(MediaType.APPLICATION_JSON).content(mapper.writeValueAsString(Map.of("token", rawToken))))
                .andExpect(status().isGone()).andExpect(jsonPath("$.accepted").value(false));
        assertEquals("EXPIRED", invitations.findById(invitation.getId()).orElseThrow().getStatus().name());
    }

    private String register(String email) throws Exception {
        String response = mvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsString(Map.of("email", email, "password", "correct horse battery staple", "displayName", "Team tester"))))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return mapper.readTree(response).get("accessToken").asString();
    }
    private UserAccount user(String token) throws Exception {
        String response = mvc.perform(get("/api/v1/auth/me").header("Authorization", bearer(token)))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return users.findById(UUID.fromString(mapper.readTree(response).get("id").asString())).orElseThrow();
    }
    private Project createProject() { return projects.save(Project.builder().name("Team test").originalRequest("Request").build()); }
    private void add(Project p, UserAccount u, ProjectRole role) { memberships.save(ProjectMembership.builder().project(p).user(u).role(role).build()); }
    private String team(Project p, String path) { return "/api/v1/projects/" + p.getId() + "/team" + path; }
    private String bearer(String token) { return "Bearer " + token; }
    private String email(String prefix) { return prefix + "-" + UUID.randomUUID() + "@example.com"; }
}
