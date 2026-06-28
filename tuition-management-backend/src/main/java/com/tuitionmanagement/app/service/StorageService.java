package com.tuitionmanagement.app.service;

import com.tuitionmanagement.app.dto.StoredFileMetadata;
import org.springframework.web.multipart.MultipartFile;

public interface StorageService {

    StoredFileMetadata uploadFile(MultipartFile file, String folder);

    void deleteFile(String fileId);

    String getFileUrl(String fileId);
}
