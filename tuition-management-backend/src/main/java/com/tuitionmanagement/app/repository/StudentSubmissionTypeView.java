package com.tuitionmanagement.app.repository;

import com.tuitionmanagement.app.domain.enums.SubmissionType;

public interface StudentSubmissionTypeView {

    Long getStudentId();

    SubmissionType getType();
}
