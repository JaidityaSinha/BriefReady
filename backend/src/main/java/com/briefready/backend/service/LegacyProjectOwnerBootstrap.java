package com.briefready.backend.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

@Component
public class LegacyProjectOwnerBootstrap implements ApplicationRunner {

    private final ProjectMembershipService membershipService;
    private final String legacyOwnerEmail;

    public LegacyProjectOwnerBootstrap(
            ProjectMembershipService membershipService,
            @Value("${app.auth.legacy-project-owner-email:}")
            String legacyOwnerEmail) {
        this.membershipService = membershipService;
        this.legacyOwnerEmail = legacyOwnerEmail;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (legacyOwnerEmail != null && !legacyOwnerEmail.isBlank()) {
            membershipService.assignUnownedProjectsToOwner(legacyOwnerEmail);
        }
    }
}
