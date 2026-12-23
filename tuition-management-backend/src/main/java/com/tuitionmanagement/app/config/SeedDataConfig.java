package com.tuitionmanagement.app.config;

import com.tuitionmanagement.app.domain.entity.SchoolClass;
import com.tuitionmanagement.app.domain.entity.Submission;
import com.tuitionmanagement.app.domain.entity.User;
import com.tuitionmanagement.app.domain.enums.ClassLevel;
import com.tuitionmanagement.app.domain.enums.RoleName;
import com.tuitionmanagement.app.domain.enums.SubmissionStatus;
import com.tuitionmanagement.app.domain.enums.SubmissionType;
import com.tuitionmanagement.app.repository.SchoolClassRepository;
import com.tuitionmanagement.app.repository.SubmissionRepository;
import com.tuitionmanagement.app.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.core.annotation.Order;
import org.springframework.security.crypto.password.PasswordEncoder;

@Configuration
@Profile({"dev", "docker"})
@ConditionalOnProperty(name = "app.seed.enabled", havingValue = "true", matchIfMissing = false)
@RequiredArgsConstructor
public class SeedDataConfig {

    private static final String SAMPLE_PASSWORD = "ChangeMe123!";
    private static final String TEST_STUDENT_EMAIL = "test.punishment.student@example.com";
    private static final String TEST_STUDENT_PASSWORD = "TestStudent123!";

    private final SchoolClassRepository schoolClassRepository;
    private final UserRepository userRepository;
    private final SubmissionRepository submissionRepository;
    private final PasswordEncoder passwordEncoder;

    @Bean
    @Order(1)
    CommandLineRunner seedSampleData() {
        return args -> {
            SchoolClass classNine = getOrCreateClass(ClassLevel.CLASS_9, "Class 9");
            SchoolClass classTen = getOrCreateClass(ClassLevel.CLASS_10, "Class 10");

            createTeacherIfMissing("teacher@example.com", "Ananya Sharma", "Mathematics");

            for (int index = 1; index <= 25; index++) {
                createStudentIfMissing(
                        "class9.student%02d@example.com".formatted(index),
                        "Class 9 Student %02d".formatted(index),
                        classNine,
                        "9-%02d".formatted(index),
                        "+91-900000%04d".formatted(index)
                );
            }

            for (int index = 1; index <= 25; index++) {
                createStudentIfMissing(
                        "class10.student%02d@example.com".formatted(index),
                        "Class 10 Student %02d".formatted(index),
                        classTen,
                        "10-%02d".formatted(index),
                        "+91-901000%04d".formatted(index)
                );
            }

            createStudentIfMissing(
                    TEST_STUDENT_EMAIL,
                    "Test Punishment Student",
                    classNine,
                    "TEST-51",
                    "+91-9999999999",
                    TEST_STUDENT_PASSWORD
            );
            createTestPunishmentSubmissionIfMissing();
            seedSampleSubmissionsIfMissing();
        };
    }

    private SchoolClass getOrCreateClass(ClassLevel classLevel, String displayName) {
        return schoolClassRepository.findByClassLevel(classLevel)
                .orElseGet(() -> {
                    SchoolClass schoolClass = new SchoolClass();
                    schoolClass.setClassLevel(classLevel);
                    schoolClass.setDisplayName(displayName);
                    return schoolClassRepository.save(schoolClass);
                });
    }

    private void createTeacherIfMissing(String email, String fullName, String subject) {
        if (userRepository.existsByEmail(email)) {
            return;
        }

        User teacher = new User();
        teacher.setFullName(fullName);
        teacher.setEmail(email);
        teacher.setPasswordHash(passwordEncoder.encode(SAMPLE_PASSWORD));
        teacher.setRole(RoleName.TEACHER);
        teacher.setSubject(subject);

        userRepository.save(teacher);
    }

    private void createStudentIfMissing(
            String email,
            String fullName,
            SchoolClass schoolClass,
            String rollNumber,
            String guardianPhone
    ) {
        if (userRepository.existsByEmail(email)) {
            return;
        }

        User student = new User();
        student.setFullName(fullName);
        student.setEmail(email);
        student.setPasswordHash(passwordEncoder.encode(SAMPLE_PASSWORD));
        student.setRole(RoleName.STUDENT);
        student.setSchoolClass(schoolClass);
        student.setRollNumber(rollNumber);
        student.setGuardianPhone(guardianPhone);

        userRepository.save(student);
    }

    private void createStudentIfMissing(
            String email,
            String fullName,
            SchoolClass schoolClass,
            String rollNumber,
            String guardianPhone,
            String password
    ) {
        if (userRepository.existsByEmail(email)) {
            return;
        }

        User student = new User();
        student.setFullName(fullName);
        student.setEmail(email);
        student.setPasswordHash(passwordEncoder.encode(password));
        student.setRole(RoleName.STUDENT);
        student.setSchoolClass(schoolClass);
        student.setRollNumber(rollNumber);
        student.setGuardianPhone(guardianPhone);

        userRepository.save(student);
    }

    private void seedSampleSubmissionsIfMissing() {
        if (submissionRepository.count() > 0) {
            return;
        }

        userRepository.findByRole(RoleName.STUDENT)
                .stream()
                .limit(30)
                .forEach(student -> {
                    createSubmission(student, SubmissionType.HOMEWORK, "Homework worksheet");
                    if (student.getId() % 2 == 0) {
                        createSubmission(student, SubmissionType.EXAM, "Weekly exam");
                    }
                    if (student.getId() % 5 == 0) {
                        createSubmission(student, SubmissionType.PUNISHMENT, "Punishment writing task");
                    }
                });
    }

    private void createSubmission(User student, SubmissionType type, String title) {
        Submission submission = new Submission();
        submission.setStudent(student);
        submission.setSchoolClass(student.getSchoolClass());
        submission.setType(type);
        submission.setStatus(SubmissionStatus.SUBMITTED);
        submission.setTitle(title + " - " + student.getFullName());
        submission.setFileUrl("https://storage.example.test/tuition-management/sample.pdf");
        submission.setFileId("demo/%s/%s".formatted(type.name().toLowerCase(), student.getId()));
        submission.setOriginalFilename("%s-sample.pdf".formatted(type.name().toLowerCase()));
        submission.setContentType("application/pdf");
        submission.setFileSizeBytes(128_000L);
        submissionRepository.save(submission);
    }

    private void createTestPunishmentSubmissionIfMissing() {
        User student = userRepository.findByEmail(TEST_STUDENT_EMAIL)
                .orElseThrow(() -> new IllegalStateException("Test punishment student was not created"));

        Submission existingSubmission = submissionRepository.findByStudentId(student.getId())
                .stream()
                .filter(submission ->
                        submission.getType() == SubmissionType.PUNISHMENT
                                && "I'm sorry".equals(submission.getTitle())
                                && submission.getDeletedAt() == null
                )
                .findFirst()
                .orElse(null);

        if (existingSubmission != null) {
            existingSubmission.setFileUrl("https://storage.example.test/tuition-management/im-sorry.pdf");
            existingSubmission.setFileId("demo/punishment/test-punishment-student-im-sorry");
            existingSubmission.setOriginalFilename("im-sorry.pdf");
            existingSubmission.setContentType("application/pdf");
            existingSubmission.setFileSizeBytes(64_000L);
            submissionRepository.save(existingSubmission);
            return;
        }

        Submission submission = new Submission();
        submission.setStudent(student);
        submission.setSchoolClass(student.getSchoolClass());
        submission.setType(SubmissionType.PUNISHMENT);
        submission.setStatus(SubmissionStatus.SUBMITTED);
        submission.setTitle("I'm sorry");
        submission.setFileUrl("https://storage.example.test/tuition-management/im-sorry.pdf");
        submission.setFileId("demo/punishment/test-punishment-student-im-sorry");
        submission.setOriginalFilename("im-sorry.pdf");
        submission.setContentType("application/pdf");
        submission.setFileSizeBytes(64_000L);
        submissionRepository.save(submission);
    }
}
