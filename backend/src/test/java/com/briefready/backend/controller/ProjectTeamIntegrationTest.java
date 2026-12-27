package com.briefready.backend.controller;

import com.briefready.backend.util.UtcDateTime;

import com.briefready.backend.entity.Project;
import com.briefready.backend.entity.ProjectMembership;
import com.briefready.backend.entity.UserAccount;
import com.briefready.backend.enums.ProjectRole;
import com.briefready.backend.repository.ProjectAuditEventRepository;
import com.briefready.backend.repository.ProjectInvitationRepository;
import com.briefready.backend.repository.ProjectMembershipRepository;
import com.briefready.backend.repository.ProjectRepository;
import com.briefready.backend.repository.OwnershipTransferRepository;
import com.briefready.backend.repository.UserAccountRepository;
import tools.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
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
    @Autowired UserAccountRepository users;
    @Autowired ProjectMembershipRepository memberships;
    @Autowired ProjectInvitationRepository invitations;
    @Autowired OwnershipTransferRepository transfers;
    @Autowired ProjectAuditEventRepository audit;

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
        String rawToken = URLDecoder.decode(response.get("acceptanceUrl").asString().split("token=")[1], StandardCharsets.UTF_8);
        UUID inviteId = UUID.fromString(response.get("id").asString());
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
    void managerCannotInviteOrManageManagersAndRemovalRevokesAccess() throws Exception {
        String ownerToken = register(email("owner"));
        String managerToken = register(email("manager"));
        String developerToken = register(email("developer"));
        Project project = createProject();
        add(project, user(ownerToken), ProjectRole.OWNER);
        add(project, user(managerToken), ProjectRole.PROJECT_MANAGER);
        add(project, user(developerToken), ProjectRole.DEVELOPER);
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
        String rawToken = response.get("acceptanceUrl").asString().split("token=")[1];
        var invitation = invitations.findById(UUID.fromString(response.get("id").asString())).orElseThrow();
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
