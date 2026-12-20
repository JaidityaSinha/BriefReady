package com.briefready.backend.dto.response;

import lombok.*;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class EvidenceDTO {

    private String tempId;

    private String text;

    private Integer startOffset;

    private Integer endOffset;
}
