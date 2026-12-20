package com.briefready.backend.controller;

import com.briefready.backend.dto.request.AnalysisRequest;
import com.briefready.backend.dto.response.PersistedAnalysisResponseDTO;
import com.briefready.backend.service.AnalysisService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/analysis")
public class AnalysisController {

    private final AnalysisService analysisService;

    public AnalysisController(AnalysisService analysisService) {
        this.analysisService = analysisService;
    }

    @PostMapping
    public ResponseEntity<PersistedAnalysisResponseDTO> analyze(
            @Valid @RequestBody AnalysisRequest request) {

        PersistedAnalysisResponseDTO response = analysisService.analyze(request);

        return ResponseEntity.ok(response);
    }
}
