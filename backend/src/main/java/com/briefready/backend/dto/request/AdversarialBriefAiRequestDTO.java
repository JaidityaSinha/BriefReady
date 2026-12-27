package com.briefready.backend.dto.request;

import java.util.Map;

public record AdversarialBriefAiRequestDTO(Map<String, Object> brief, String analyst) {
}
