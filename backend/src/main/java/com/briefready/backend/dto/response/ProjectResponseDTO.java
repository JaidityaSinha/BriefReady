package com.briefready.backend.dto.response;

import lombok.*;

import java.time.LocalDateTime;
import java.util.UUID;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ProjectResponseDTO {

    private UUID id;

    private String name;

    private String originalRequest;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;
}
