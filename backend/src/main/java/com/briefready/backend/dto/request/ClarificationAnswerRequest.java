package com.briefready.backend.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import lombok.*;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ClarificationAnswerRequest {

    @NotBlank
    @Size(max = 10000)
    private String answer;

    @NotNull
    @PositiveOrZero
    private Integer expectedVersionNumber;
}
