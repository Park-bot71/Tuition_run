package com.tuitionmanagement.app.service.impl;

import com.tuitionmanagement.app.cache.CacheInvalidationService;
import com.tuitionmanagement.app.cache.CacheNames;
import com.tuitionmanagement.app.domain.entity.SchoolClass;
import com.tuitionmanagement.app.domain.entity.User;
import com.tuitionmanagement.app.domain.enums.ClassLevel;
import com.tuitionmanagement.app.domain.enums.DomainEventType;
import com.tuitionmanagement.app.domain.enums.RoleName;
import com.tuitionmanagement.app.domain.enums.SubmissionType;
import com.tuitionmanagement.app.dto.common.PageResponse;
import com.tuitionmanagement.app.dto.teacher.CreateStudentRequest;
import com.tuitionmanagement.app.dto.teacher.StudentManagementResponse;
import com.tuitionmanagement.app.dto.teacher.TodaySubmissionStatusResponse;
import com.tuitionmanagement.app.event.OutboxEventPublisher;
import com.tuitionmanagement.app.exception.BadRequestException;
import com.tuitionmanagement.app.exception.ConflictException;
import com.tuitionmanagement.app.exception.ResourceNotFoundException;
import com.tuitionmanagement.app.repository.SchoolClassRepository;
import com.tuitionmanagement.app.repository.StudentSubmissionTypeView;
import com.tuitionmanagement.app.repository.SubmissionRepository;
import com.tuitionmanagement.app.repository.UserRepository;
import com.tuitionmanagement.app.service.TeacherStudentService;
import lombok.RequiredArgsConstructor;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class TeacherStudentServiceImpl implements TeacherStudentService {

    private final UserRepository userRepository;
    private final SchoolClassRepository schoolClassRepository;
    private final SubmissionRepository submissionRepository;
    private final PasswordEncoder passwordEncoder;
    private final CacheInvalidationService cacheInvalidationService;
    private final OutboxEventPublisher outboxEventPublisher;
    private final Clock clock;

    @Override
    @Transactional
    public StudentManagementResponse createStudent(CreateStudentRequest request) {
        String email = request.email().trim().toLowerCase();
        if (userRepository.existsByEmail(email)) {
            throw new ConflictException("A user with this email already exists");
        }

        SchoolClass schoolClass = schoolClassRepository.findByClassLevel(request.classLevel())
                .orElseThrow(() -> new ResourceNotFoundException("School class not found: " + request.classLevel()));

        User student = new User();
        student.setFullName(request.fullName().trim());
        student.setEmail(email);
        student.setPasswordHash(passwordEncoder.encode(request.password()));
        student.setRole(RoleName.STUDENT);
        student.setSchoolClass(schoolClass);
        student.setRollNumber(blankToNull(request.rollNumber()));
        student.setGuardianPhone(blankToNull(request.guardianPhone()));
        student.setEnabled(true);

        User savedStudent = userRepository.save(student);
        cacheInvalidationService.evictAfterStudentMutation(savedStudent.getId(), schoolClass.getClassLevel());
        outboxEventPublisher.publish(
                DomainEventType.StudentRegistered,
                "User",
                String.valueOf(savedStudent.getId()),
                "student:" + savedStudent.getId(),
                Map.of(
                        "studentId", savedStudent.getId(),
                        "fullName", savedStudent.getFullName(),
                        "email", savedStudent.getEmail(),
                        "classLevel", schoolClass.getClassLevel().name()
                )
        );
        return StudentManagementResponse.from(savedStudent, emptyTodayStatus());
    }

    @Override
    @Transactional
    public void removeStudent(Long studentId) {
        User student = userRepository.findByIdAndRole(studentId, RoleName.STUDENT)
                .orElseThrow(() -> new ResourceNotFoundException("Student not found"));

        student.setEnabled(false);
        userRepository.save(student);
        ClassLevel classLevel = student.getSchoolClass() != null ? student.getSchoolClass().getClassLevel() : null;
        cacheInvalidationService.evictAfterStudentMutation(student.getId(), classLevel);
    }

    @Override
    @Cacheable(cacheNames = CacheNames.TEACHER_CLASS_ROSTER, key = "#classLevel.name()")
    @Transactional(readOnly = true)
    public List<StudentManagementResponse> listStudentsByClass(ClassLevel classLevel) {
        List<User> students = userRepository.findByRoleAndEnabledTrueAndSchoolClassClassLevelOrderByFullNameAsc(
                RoleName.STUDENT,
                classLevel
        );

        return toResponsesWithTodayStatus(students);
    }

    @Override
    @Transactional(readOnly = true)
    public List<StudentManagementResponse> searchStudentsByName(String name) {
        String searchTerm = name == null ? "" : name.trim();
        if (searchTerm.length() < 2) {
            throw new BadRequestException("Search term must be at least 2 characters long");
        }

        List<User> students = userRepository.findByRoleAndEnabledTrueAndFullNameContainingIgnoreCaseOrderByFullNameAsc(
                RoleName.STUDENT,
                searchTerm
        );

        return toResponsesWithTodayStatus(students);
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<StudentManagementResponse> listStudentsPaged(ClassLevel classLevel, String search, int page, int size) {
        int safePage = Math.max(0, page);
        int safeSize = Math.min(100, Math.max(1, size));
        String cleanSearch = (search == null || search.isBlank()) ? null : search.trim();
        Page<User> result = userRepository.findActiveStudentsPaged(
                RoleName.STUDENT,
                classLevel,
                cleanSearch,
                PageRequest.of(safePage, safeSize, Sort.by(Sort.Direction.ASC, "fullName", "id"))
        );
        List<StudentManagementResponse> mapped = toResponsesWithTodayStatus(result.getContent());
        return PageResponse.of(mapped, result.getNumber(), result.getSize(), result.getTotalElements());
    }

    private List<StudentManagementResponse> toResponsesWithTodayStatus(List<User> students) {
        Map<Long, EnumSet<SubmissionType>> submittedTypesByStudentId = findTodaySubmissionTypes(students);

        return students.stream()
                .map(student -> StudentManagementResponse.from(
                        student,
                        toTodayStatus(submittedTypesByStudentId.getOrDefault(student.getId(), EnumSet.noneOf(SubmissionType.class)))
                ))
                .toList();
    }

    private Map<Long, EnumSet<SubmissionType>> findTodaySubmissionTypes(List<User> students) {
        List<Long> studentIds = students.stream().map(User::getId).toList();
        if (studentIds.isEmpty()) {
            return Map.of();
        }

        ZoneId zoneId = clock.getZone();
        LocalDate today = LocalDate.now(clock);
        Instant startInclusive = today.atStartOfDay(zoneId).toInstant();
        Instant endExclusive = today.plusDays(1).atStartOfDay(zoneId).toInstant();

        List<StudentSubmissionTypeView> rows = submissionRepository.findSubmittedTypesForStudentsBetween(
                studentIds,
                startInclusive,
                endExclusive
        );

        Map<Long, EnumSet<SubmissionType>> submittedTypesByStudentId = new HashMap<>();
        for (StudentSubmissionTypeView row : rows) {
            submittedTypesByStudentId
                    .computeIfAbsent(row.getStudentId(), ignored -> EnumSet.noneOf(SubmissionType.class))
                    .add(row.getType());
        }

        return submittedTypesByStudentId;
    }

    private TodaySubmissionStatusResponse toTodayStatus(EnumSet<SubmissionType> submittedTypes) {
        return new TodaySubmissionStatusResponse(
                submittedTypes.contains(SubmissionType.HOMEWORK),
                submittedTypes.contains(SubmissionType.EXAM),
                submittedTypes.contains(SubmissionType.PUNISHMENT)
        );
    }

    private TodaySubmissionStatusResponse emptyTodayStatus() {
        return new TodaySubmissionStatusResponse(false, false, false);
    }

    private String blankToNull(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.trim();
    }
}
