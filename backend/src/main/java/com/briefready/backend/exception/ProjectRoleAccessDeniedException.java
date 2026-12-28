package com.briefready.backend.exception;

import org.springframework.security.access.AccessDeniedException;

public class ProjectRoleAccessDeniedException extends AccessDeniedException {
    public ProjectRoleAccessDeniedException(String message) {
        super(message);
    }
}