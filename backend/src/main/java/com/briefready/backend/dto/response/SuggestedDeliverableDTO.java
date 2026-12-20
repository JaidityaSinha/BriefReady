package com.briefready.backend.dto.response;

import lombok.*;

import java.util.List;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class SuggestedDeliverableDTO {

    private String tempId;

    private String title;

    private String description;

    private List<String> basedOn;
}
