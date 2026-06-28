package com.tuitionmanagement.app.validation;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import org.springframework.web.multipart.MultipartFile;

import java.util.Locale;

public class PdfFileValidator implements ConstraintValidator<PdfFile, MultipartFile> {

    private static final String PDF_CONTENT_TYPE = "application/pdf";

    @Override
    public boolean isValid(MultipartFile file, ConstraintValidatorContext context) {
        if (file == null) {
            return true;
        }

        String originalFilename = file.getOriginalFilename();
        boolean hasPdfExtension = originalFilename != null
                && originalFilename.toLowerCase(Locale.ROOT).endsWith(".pdf");

        return !file.isEmpty()
                && PDF_CONTENT_TYPE.equalsIgnoreCase(file.getContentType())
                && hasPdfExtension;
    }
}
