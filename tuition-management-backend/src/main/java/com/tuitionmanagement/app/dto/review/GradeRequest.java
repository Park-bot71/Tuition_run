package com.tuitionmanagement.app.dto.review;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record GradeRequest(
        @NotBlank
        @Size(max = 20)
        String grade
) {
}
