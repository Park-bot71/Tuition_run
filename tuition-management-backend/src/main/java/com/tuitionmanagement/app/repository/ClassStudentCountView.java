package com.tuitionmanagement.app.repository;

import com.tuitionmanagement.app.domain.enums.ClassLevel;

public interface ClassStudentCountView {

    ClassLevel getClassLevel();

    Long getTotal();
}
