package com.briefready.backend.dto.request;

import lombok.*;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ScopeChangeApplicationRequest {

    private Boolean confirmed;
}
