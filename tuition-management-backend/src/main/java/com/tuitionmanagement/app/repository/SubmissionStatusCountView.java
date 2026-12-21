package com.tuitionmanagement.app.repository;

import com.tuitionmanagement.app.domain.enums.ClassLevel;
import com.tuitionmanagement.app.domain.enums.SubmissionStatus;
import com.tuitionmanagement.app.domain.enums.SubmissionType;

public interface SubmissionStatusCountView {

    ClassLevel getClassLevel();

    SubmissionType getType();

    SubmissionStatus getStatus();

    Long getTotal();
}
