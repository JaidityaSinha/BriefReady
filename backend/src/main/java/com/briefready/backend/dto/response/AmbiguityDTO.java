package com.briefready.backend.dto.response;

import lombok.*;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class AmbiguityDTO {

    private String tempId;

    private String phrase;

    private String issue;

    private String question;
}
