package com.tuitionmanagement.app.cache;

import com.tuitionmanagement.app.domain.enums.ClassLevel;

import java.io.Serializable;

public record SchoolClassInfo(
        Long id,
        ClassLevel classLevel,
        String displayName
) implements Serializable {
}
