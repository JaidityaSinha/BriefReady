package com.briefready.backend.dto.response;

import lombok.*;

import java.util.List;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ScopeDriftResponseDTO {

    private List<ScopeDriftChangeDTO> changes;
}
