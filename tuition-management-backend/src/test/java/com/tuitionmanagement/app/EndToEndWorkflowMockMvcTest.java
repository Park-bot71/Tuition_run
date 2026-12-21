package com.tuitionmanagement.app;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tuitionmanagement.app.domain.entity.Submission;
import com.tuitionmanagement.app.domain.enums.StorageProviderType;
import com.tuitionmanagement.app.dto.StoredFileMetadata;
import com.tuitionmanagement.app.repository.SubmissionRepository;
import com.tuitionmanagement.app.service.StorageService;
import com.tuitionmanagement.app.service.impl.SubmissionCleanupServiceImpl;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = {
        "spring.profiles.active=dev",
        "spring.datasource.url=jdbc:h2:mem:e2etest;MODE=MySQL;DATABASE_TO_LOWER=TRUE;CASE_INSENSITIVE_IDENTIFIERS=TRUE;DB_CLOSE_DELAY=-1",
        "spring.jpa.hibernate.ddl-auto=validate",
        "app.seed.enabled=true",
        "app.cache.backend=simple",
        "app.kafka.enabled=false",
        "cleanup.submissions.scheduler-enabled=false",
        "security.jwt.secret=e2e-integration-test-jwt-secret-key-at-least-32-bytes"
})
class EndToEndWorkflowMockMvcTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private SubmissionRepository submissionRepository;

    @Autowired
    private SubmissionCleanupServiceImpl cleanupService;

    @MockitoBean
    private StorageService storageService;

    @Test
    void fullTeacherStudentAuthStorageCacheRetentionWorkflow() throws Exception {
        when(storageService.getActiveProvider()).thenReturn(StorageProviderType.MINIO);
        when(storageService.uploadFile(any(), anyString())).thenReturn(new StoredFileMetadata(
                "students/e2e/hw-1.pdf",
                "http://minio.local/tuition-desk/students/e2e/hw-1.pdf",
                "algebra.pdf",
                "application/pdf",
                120L,
                StorageProviderType.MINIO,
                "abc123"
        ));
        when(storageService.generateSignedDownloadUrl(any(), anyString(), any()))
                .thenReturn("http://minio.local/signed/hw-1.pdf?sig=ok");
        when(storageService.listObjectKeys(any(), anyString())).thenReturn(List.of());
        doNothing().when(storageService).deleteFile(any(), anyString());

        // 1. Invalid login returns 401 JSON ApiError (not 500)
        mockMvc.perform(post("/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "email", "teacher@example.com",
                                "password", "WrongPassword!"
                        ))))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401));

        // 2. Teacher login succeeds
        String teacherToken = login("teacher@example.com", "ChangeMe123!");

        // 3. Teacher cannot call student-only endpoints (403)
        mockMvc.perform(get("/api/students/dashboard/summary")
                        .header("Authorization", "Bearer " + teacherToken))
                .andExpect(status().isForbidden());

        // 4. Teacher creates a synthetic student
        MvcResult createdStudentRes = mockMvc.perform(post("/api/teachers/students")
                        .header("Authorization", "Bearer " + teacherToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "fullName", "E2E Synthetic Student",
                                "email", "e2e.student@example.com",
                                "password", "Synthetic123!",
                                "classLevel", "CLASS_9",
                                "rollNumber", "E2E-01"
                        ))))
                .andExpect(status().isCreated())
                .andReturn();
        long studentId = objectMapper.readTree(createdStudentRes.getResponse().getContentAsString()).get("id").asLong();

        // 5. Student logs in & cannot access teacher endpoints (403)
        String studentToken = login("e2e.student@example.com", "Synthetic123!");
        mockMvc.perform(get("/api/teachers/dashboard/stats")
                        .header("Authorization", "Bearer " + studentToken))
                .andExpect(status().isForbidden());

        // 6. Spoofed non-PDF rejected with 400
        MockMultipartFile spoofedPdf = new MockMultipartFile(
                "file", "fake.pdf", "application/pdf", "not a real pdf".getBytes(StandardCharsets.UTF_8)
        );
        mockMvc.perform(multipart("/api/submissions")
                        .file(spoofedPdf)
                        .param("title", "Fake PDF")
                        .param("type", "homework")
                        .header("Authorization", "Bearer " + studentToken))
                .andExpect(status().isBadRequest());

        // 7. Valid PDF upload succeeds
        MockMultipartFile realPdf = new MockMultipartFile(
                "file", "algebra.pdf", "application/pdf",
                "%PDF-1.4\n1 0 obj<<>>endobj\n%%EOF".getBytes(StandardCharsets.US_ASCII)
        );
        MvcResult uploadRes = mockMvc.perform(multipart("/api/submissions")
                        .file(realPdf)
                        .param("title", "E2E Algebra Sheet")
                        .param("type", "homework")
                        .header("Authorization", "Bearer " + studentToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.storageProvider").value("MINIO"))
                .andReturn();
        long submissionId = objectMapper.readTree(uploadRes.getResponse().getContentAsString()).get("id").asLong();

        // 8. Teacher reads dashboard stats twice (miss then hit) & grades submission (invalidates cache)
        MvcResult stats1 = mockMvc.perform(get("/api/teachers/dashboard/stats")
                        .header("Authorization", "Bearer " + teacherToken))
                .andExpect(status().isOk())
                .andReturn();
        long initialGraded = objectMapper.readTree(stats1.getResponse().getContentAsString()).get("gradedCount").asLong();

        mockMvc.perform(get("/api/teachers/dashboard/stats")
                        .header("Authorization", "Bearer " + teacherToken))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/admin/cache/stats")
                        .header("Authorization", "Bearer " + teacherToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalHits").value(1));

        mockMvc.perform(patch("/api/teachers/submissions/" + submissionId + "/grade")
                        .header("Authorization", "Bearer " + teacherToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"grade\":\"A+\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.grade").value("A+"));

        mockMvc.perform(post("/api/teachers/submissions/" + submissionId + "/remarks")
                        .header("Authorization", "Bearer " + teacherToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"message\":\"Well structured work!\"}"))
                .andExpect(status().isOk());

        // Cache was invalidated on commit, so gradedCount incremented
        MvcResult statsAfterGrade = mockMvc.perform(get("/api/teachers/dashboard/stats")
                        .header("Authorization", "Bearer " + teacherToken))
                .andExpect(status().isOk())
                .andReturn();
        long updatedGraded = objectMapper.readTree(statsAfterGrade.getResponse().getContentAsString()).get("gradedCount").asLong();
        assertThat(updatedGraded).isEqualTo(initialGraded + 1);

        // 9. Student retrieves own submission & signed download URL
        mockMvc.perform(get("/api/submissions/" + submissionId)
                        .header("Authorization", "Bearer " + studentToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.grade").value("A+"))
                .andExpect(jsonPath("$.remarks[0].message").value("Well structured work!"));

        mockMvc.perform(get("/api/files/submissions/" + submissionId + "/download-url")
                        .header("Authorization", "Bearer " + studentToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.url").value("http://minio.local/signed/hw-1.pdf?sig=ok"));

        // 10. Simulate 11 days passing -> retention cleanup expires PDF but preserves grade & remarks
        Submission sub = submissionRepository.findById(submissionId).orElseThrow();
        sub.setReviewedAt(Instant.now().minus(Duration.ofDays(11)));
        submissionRepository.saveAndFlush(sub);

        int expired = cleanupService.cleanupEligibleSubmissions("TEST");
        assertThat(expired).isEqualTo(1);

        mockMvc.perform(get("/api/files/submissions/" + submissionId + "/download-url")
                        .header("Authorization", "Bearer " + studentToken))
                .andExpect(status().isGone());

        mockMvc.perform(get("/api/students/submissions/graded")
                        .header("Authorization", "Bearer " + studentToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].grade").value("A+"))
                .andExpect(jsonPath("$[0].fileExpired").value(true))
                .andExpect(jsonPath("$[0].remarks[0].message").value("Well structured work!"));

        // 11. Disable student -> existing valid JWT immediately rejected with 401
        mockMvc.perform(delete("/api/teachers/students/" + studentId)
                        .header("Authorization", "Bearer " + teacherToken))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/students/dashboard/summary")
                        .header("Authorization", "Bearer " + studentToken))
                .andExpect(status().isUnauthorized());
    }

    private String login(String email, String password) throws Exception {
        MvcResult result = mockMvc.perform(post("/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "email", email,
                                "password", password
                        ))))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode json = objectMapper.readTree(result.getResponse().getContentAsString());
        return json.get("accessToken").asText();
    }
}
