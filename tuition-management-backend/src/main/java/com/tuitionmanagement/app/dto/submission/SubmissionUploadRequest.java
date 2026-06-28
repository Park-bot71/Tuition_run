package com.tuitionmanagement.app.dto.submission;

import com.tuitionmanagement.app.validation.MaxFileSize;
import com.tuitionmanagement.app.validation.PdfFile;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;
import org.springframework.web.multipart.MultipartFile;

@Getter
@Setter
public class SubmissionUploadRequest {

    @NotBlank
    @Size(max = 180)
    private String title;

    @NotBlank
    private String type;

    @NotNull
    @PdfFile
    @MaxFileSize
    private MultipartFile file;
}
