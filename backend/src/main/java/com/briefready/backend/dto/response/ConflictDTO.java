package com.briefready.backend.dto.response;

import lombok.*;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ConflictDTO {

    private String tempId;

    private String description;

    private String firstStatement;

    private String secondStatement;

    private String question;
}
