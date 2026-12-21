package com.tuitionmanagement.app.dto.review;

import com.tuitionmanagement.app.validation.AllowedResponseFile;
import com.tuitionmanagement.app.validation.MaxFileSize;
import com.tuitionmanagement.app.validation.NonEmptyFile;
import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;
import org.springframework.web.multipart.MultipartFile;

@Getter
@Setter
public class ResponseFileUploadRequest {

    @NotNull
    @NonEmptyFile
    @AllowedResponseFile
    @MaxFileSize
    private MultipartFile file;
}
