package com.tuitionmanagement.app.cleanup;

import com.tuitionmanagement.app.domain.entity.Submission;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SubmissionRetentionPolicyTest {

    private static final Instant NOW = Instant.parse("2026-05-21T00:00:00Z");

    private final SubmissionRetentionPolicy policy = new SubmissionRetentionPolicy(Duration.ofDays(10));

    @Test
    void isEligibleWhenReviewedAtIsExactlyOnCutoff() {
        Submission submission = new Submission();
        submission.setReviewedAt(NOW.minus(Duration.ofDays(10)));

        assertThat(policy.isEligibleForDeletion(submission, NOW)).isTrue();
    }

    @Test
    void isNotEligibleWhenReviewedAtIsAfterCutoff() {
        Submission submission = new Submission();
        submission.setReviewedAt(NOW.minus(Duration.ofDays(9)).minus(Duration.ofHours(23)));

        assertThat(policy.isEligibleForDeletion(submission, NOW)).isFalse();
    }

    @Test
    void isEligibleWhenUsedAtIsOlderThanCutoff() {
        Submission submission = new Submission();
        submission.setUsedAt(NOW.minus(Duration.ofDays(11)));

        assertThat(policy.isEligibleForDeletion(submission, NOW)).isTrue();
    }

    @Test
    void usesEarliestReviewedOrUsedTimestamp() {
        Submission submission = new Submission();
        submission.setReviewedAt(NOW.minus(Duration.ofDays(2)));
        submission.setUsedAt(NOW.minus(Duration.ofDays(12)));

        assertThat(policy.firstRetentionStartAt(submission)).contains(NOW.minus(Duration.ofDays(12)));
        assertThat(policy.isEligibleForDeletion(submission, NOW)).isTrue();
    }

    @Test
    void isNotEligibleWithoutReviewedOrUsedTimestamp() {
        Submission submission = new Submission();

        assertThat(policy.isEligibleForDeletion(submission, NOW)).isFalse();
    }

    @Test
    void isNotEligibleAfterSoftDelete() {
        Submission submission = new Submission();
        submission.setReviewedAt(NOW.minus(Duration.ofDays(20)));
        submission.setDeletedAt(NOW.minus(Duration.ofDays(1)));

        assertThat(policy.isEligibleForDeletion(submission, NOW)).isFalse();
    }

    @Test
    void isNotEligibleAfterFileAlreadyExpired() {
        Submission submission = new Submission();
        submission.setReviewedAt(NOW.minus(Duration.ofDays(20)));
        submission.setFileDeletedAt(NOW.minus(Duration.ofDays(1)));

        assertThat(policy.isEligibleForDeletion(submission, NOW)).isFalse();
    }

    @Test
    void rejectsNonPositiveRetentionPeriod() {
        assertThatThrownBy(() -> new SubmissionRetentionPolicy(Duration.ZERO))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Retention period must be positive");
    }
}
