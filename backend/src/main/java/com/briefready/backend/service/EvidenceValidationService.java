package com.briefready.backend.service;

import com.briefready.backend.dto.response.EvidenceDTO;
import org.springframework.stereotype.Service;

@Service
public class EvidenceValidationService {

    public boolean isValid(String originalRequest, EvidenceDTO evidence) {

        if (originalRequest == null || evidence == null) {
            return false;
        }

        if (evidence.getText() == null ||
                evidence.getStartOffset() == null ||
                evidence.getEndOffset() == null) {
            return false;
        }

        int start = evidence.getStartOffset();
        int end = evidence.getEndOffset();

        int codePointLength = originalRequest.codePointCount(
                0, originalRequest.length()
        );

        if (start < 0 || end <= start || end > codePointLength) {
            return false;
        }

        int startIndex = originalRequest.offsetByCodePoints(0, start);
        int endIndex = originalRequest.offsetByCodePoints(0, end);

        String actualText = originalRequest.substring(startIndex, endIndex);

        return actualText.equals(evidence.getText());
    }
}
