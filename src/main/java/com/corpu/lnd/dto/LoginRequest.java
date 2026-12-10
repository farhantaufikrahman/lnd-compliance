package com.corpu.lnd.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record LoginRequest(
        @NotBlank(message = "is required") @Size(max = 20, message = "must be at most 20 characters") String nip,
        @NotBlank(message = "is required") @Size(max = 100, message = "must be at most 100 characters") String password
) {
}