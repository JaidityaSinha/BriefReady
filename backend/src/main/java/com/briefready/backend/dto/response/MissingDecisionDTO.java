package com.briefready.backend.dto.response;

import lombok.*;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class MissingDecisionDTO {

    private String tempId;

    private String topic;

    private String question;
}
