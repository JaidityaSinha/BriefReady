package com.briefready.backend.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.*;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ScopeDriftAnalysisRequest {

    @NotBlank
    @Size(max = 10000)
    private String newClientRequest;
}
