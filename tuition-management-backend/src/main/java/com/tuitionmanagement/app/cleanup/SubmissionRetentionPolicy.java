package com.tuitionmanagement.app.cleanup;

import com.tuitionmanagement.app.domain.entity.Submission;

import java.time.Duration;
import java.time.Instant;
import java.util.Optional;

public class SubmissionRetentionPolicy {

    private final Duration retentionPeriod;

    public SubmissionRetentionPolicy(Duration retentionPeriod) {
        if (retentionPeriod.isNegative() || retentionPeriod.isZero()) {
            throw new IllegalArgumentException("Retention period must be positive");
        }

        this.retentionPeriod = retentionPeriod;
    }

    public Duration getRetentionPeriod() {
        return retentionPeriod;
    }

    public Instant cutoff(Instant now) {
        return now.minus(retentionPeriod);
    }

    public boolean isEligibleForDeletion(Submission submission, Instant now) {
        if (submission.getDeletedAt() != null || submission.getFileDeletedAt() != null) {
            return false;
        }

        Instant cutoff = cutoff(now);
        return firstRetentionStartAt(submission)
                .map(startedAt -> !startedAt.isAfter(cutoff))
                .orElse(false);
    }

    public Optional<Instant> firstRetentionStartAt(Submission submission) {
        Instant reviewedAt = submission.getReviewedAt();
        Instant usedAt = submission.getUsedAt();

        if (reviewedAt == null) {
            return Optional.ofNullable(usedAt);
        }

        if (usedAt == null) {
            return Optional.of(reviewedAt);
        }

        return Optional.of(reviewedAt.isBefore(usedAt) ? reviewedAt : usedAt);
    }
}
