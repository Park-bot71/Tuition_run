package com.tuitionmanagement.app.validation;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;

import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;

class PdfFileValidatorTest {

    private final PdfFileValidator validator = new PdfFileValidator();

    @Test
    void acceptsRealPdfWithMagicBytes() {
        MockMultipartFile file = new MockMultipartFile(
                "file",
                "homework.pdf",
                "application/pdf",
                "%PDF-1.4\n1 0 obj\n<<>>\nendobj\n%%EOF".getBytes(StandardCharsets.US_ASCII)
        );
        assertThat(validator.isValid(file, null)).isTrue();
    }

    @Test
    void rejectsSpoofedPdfWithoutMagicBytes() {
        MockMultipartFile file = new MockMultipartFile(
                "file",
                "fake.pdf",
                "application/pdf",
                "this is plain text pretending to be a pdf".getBytes(StandardCharsets.UTF_8)
        );
        assertThat(validator.isValid(file, null)).isFalse();
    }

    @Test
    void rejectsEmptyOrNonPdfFile() {
        MockMultipartFile empty = new MockMultipartFile("file", "empty.pdf", "application/pdf", new byte[0]);
        MockMultipartFile png = new MockMultipartFile("file", "pic.png", "image/png", "%PDF-1.4".getBytes(StandardCharsets.US_ASCII));

        assertThat(validator.isValid(empty, null)).isFalse();
        assertThat(validator.isValid(png, null)).isFalse();
    }
}
