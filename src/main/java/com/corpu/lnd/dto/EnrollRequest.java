package com.corpu.lnd.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record EnrollRequest(
        @NotBlank(message = "is required") @Size(max = 20, message = "must be at most 20 characters") String employeeNip,
        @NotBlank(message = "is required") @Size(max = 50, message = "must be at most 50 characters") String courseCode
) {
}