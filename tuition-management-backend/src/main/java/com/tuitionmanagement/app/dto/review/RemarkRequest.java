package com.tuitionmanagement.app.dto.review;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record RemarkRequest(
        @NotBlank
        @Size(max = 1000)
        String message
) {
}
