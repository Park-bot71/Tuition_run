package com.tuitionmanagement.app.validation;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Locale;

public class PdfFileValidator implements ConstraintValidator<PdfFile, MultipartFile> {

    private static final String PDF_CONTENT_TYPE = "application/pdf";
    private static final byte[] PDF_MAGIC_BYTES = "%PDF-".getBytes(StandardCharsets.US_ASCII);

    @Override
    public boolean isValid(MultipartFile file, ConstraintValidatorContext context) {
        if (file == null) {
            return true;
        }

        String originalFilename = file.getOriginalFilename();
        boolean hasPdfExtension = originalFilename != null
                && originalFilename.toLowerCase(Locale.ROOT).endsWith(".pdf");

        if (file.isEmpty() || !PDF_CONTENT_TYPE.equalsIgnoreCase(file.getContentType()) || !hasPdfExtension) {
            return false;
        }

        return hasPdfMagicBytes(file);
    }

    private boolean hasPdfMagicBytes(MultipartFile file) {
        try (InputStream inputStream = file.getInputStream()) {
            byte[] header = new byte[PDF_MAGIC_BYTES.length];
            int read = inputStream.readNBytes(header, 0, header.length);
            return read == PDF_MAGIC_BYTES.length && Arrays.equals(header, PDF_MAGIC_BYTES);
        } catch (IOException exception) {
            return false;
        }
    }
}
