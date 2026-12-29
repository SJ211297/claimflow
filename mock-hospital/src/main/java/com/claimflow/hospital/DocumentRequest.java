package com.claimflow.hospital;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record DocumentRequest(
        @NotBlank @Size(max = 30) String claimNo,
        @NotBlank @Size(max = 30) String docType
) {
}
