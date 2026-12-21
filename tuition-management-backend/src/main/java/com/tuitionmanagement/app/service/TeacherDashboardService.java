package com.tuitionmanagement.app.service;

import com.tuitionmanagement.app.cache.CacheNames;
import com.tuitionmanagement.app.domain.enums.ClassLevel;
import com.tuitionmanagement.app.domain.enums.RoleName;
import com.tuitionmanagement.app.domain.enums.SubmissionStatus;
import com.tuitionmanagement.app.domain.enums.SubmissionType;
import com.tuitionmanagement.app.dto.teacher.ClassStatsResponse;
import com.tuitionmanagement.app.dto.teacher.DashboardStatsResponse;
import com.tuitionmanagement.app.repository.ClassStudentCountView;
import com.tuitionmanagement.app.repository.SubmissionRepository;
import com.tuitionmanagement.app.repository.SubmissionStatusCountView;
import com.tuitionmanagement.app.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class TeacherDashboardService {

    private final UserRepository userRepository;
    private final SubmissionRepository submissionRepository;

    @Cacheable(cacheNames = CacheNames.TEACHER_DASHBOARD_STATS, key = "'global'")
    @Transactional(readOnly = true)
    public DashboardStatsResponse getDashboardStats() {
        Map<ClassLevel, Long> studentCounts = new EnumMap<>(ClassLevel.class);
        for (ClassStudentCountView row : userRepository.countActiveStudentsByClass(RoleName.STUDENT)) {
            studentCounts.put(row.getClassLevel(), row.getTotal());
        }

        List<SubmissionStatusCountView> rows = submissionRepository.aggregateStatusCounts();
        Map<ClassLevel, MutableClassStats> byClassMutable = new EnumMap<>(ClassLevel.class);
        for (ClassLevel level : ClassLevel.values()) {
            MutableClassStats stats = new MutableClassStats(level);
            stats.activeStudents = studentCounts.getOrDefault(level, 0L);
            byClassMutable.put(level, stats);
        }

        long totalSubmissions = 0;
        long pendingCount = 0;
        long reviewedCount = 0;
        long gradedCount = 0;
        long homeworkPending = 0;
        long examPending = 0;
        long punishmentPending = 0;

        for (SubmissionStatusCountView row : rows) {
            long count = row.getTotal();
            MutableClassStats classStats = byClassMutable.computeIfAbsent(row.getClassLevel(), MutableClassStats::new);
            totalSubmissions += count;
            classStats.totalSubmissions += count;

            if (row.getStatus() == SubmissionStatus.SUBMITTED) {
                pendingCount += count;
                classStats.pendingSubmissions += count;
                if (row.getType() == SubmissionType.HOMEWORK) {
                    homeworkPending += count;
                    classStats.homeworkPending += count;
                } else if (row.getType() == SubmissionType.EXAM) {
                    examPending += count;
                    classStats.examPending += count;
                } else if (row.getType() == SubmissionType.PUNISHMENT) {
                    punishmentPending += count;
                    classStats.punishmentPending += count;
                }
            } else if (row.getStatus() == SubmissionStatus.REVIEWED) {
                reviewedCount += count;
                classStats.reviewedSubmissions += count;
            } else if (row.getStatus() == SubmissionStatus.GRADED) {
                gradedCount += count;
                classStats.gradedSubmissions += count;
            }
        }

        Map<String, ClassStatsResponse> byClass = new LinkedHashMap<>();
        for (ClassLevel level : ClassLevel.values()) {
            byClass.put(level.name(), byClassMutable.get(level).toResponse());
        }

        long classNineStudents = studentCounts.getOrDefault(ClassLevel.CLASS_9, 0L);
        long classTenStudents = studentCounts.getOrDefault(ClassLevel.CLASS_10, 0L);

        return new DashboardStatsResponse(
                classNineStudents + classTenStudents,
                classNineStudents,
                classTenStudents,
                totalSubmissions,
                pendingCount,
                reviewedCount,
                gradedCount,
                homeworkPending,
                examPending,
                punishmentPending,
                byClass
        );
    }

    @Cacheable(cacheNames = CacheNames.TEACHER_CLASS_STATS, key = "#classLevel.name()")
    @Transactional(readOnly = true)
    public ClassStatsResponse getClassStats(ClassLevel classLevel) {
        MutableClassStats stats = new MutableClassStats(classLevel);
        stats.activeStudents = userRepository.countByRoleAndEnabledTrueAndSchoolClassClassLevel(RoleName.STUDENT, classLevel);

        for (SubmissionStatusCountView row : submissionRepository.aggregateStatusCountsByClass(classLevel)) {
            long count = row.getTotal();
            stats.totalSubmissions += count;
            if (row.getStatus() == SubmissionStatus.SUBMITTED) {
                stats.pendingSubmissions += count;
                if (row.getType() == SubmissionType.HOMEWORK) {
                    stats.homeworkPending += count;
                } else if (row.getType() == SubmissionType.EXAM) {
                    stats.examPending += count;
                } else if (row.getType() == SubmissionType.PUNISHMENT) {
                    stats.punishmentPending += count;
                }
            } else if (row.getStatus() == SubmissionStatus.REVIEWED) {
                stats.reviewedSubmissions += count;
            } else if (row.getStatus() == SubmissionStatus.GRADED) {
                stats.gradedSubmissions += count;
            }
        }
        return stats.toResponse();
    }

    private static final class MutableClassStats {
        final ClassLevel classLevel;
        long activeStudents;
        long totalSubmissions;
        long pendingSubmissions;
        long reviewedSubmissions;
        long gradedSubmissions;
        long homeworkPending;
        long examPending;
        long punishmentPending;

        MutableClassStats(ClassLevel classLevel) {
            this.classLevel = classLevel;
        }

        ClassStatsResponse toResponse() {
            return new ClassStatsResponse(
                    classLevel,
                    activeStudents,
                    totalSubmissions,
                    pendingSubmissions,
                    reviewedSubmissions,
                    gradedSubmissions,
                    homeworkPending,
                    examPending,
                    punishmentPending
            );
        }
    }
}
