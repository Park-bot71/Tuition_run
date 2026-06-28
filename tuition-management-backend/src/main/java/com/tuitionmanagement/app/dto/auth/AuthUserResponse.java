package com.tuitionmanagement.app.dto.auth;

import com.tuitionmanagement.app.domain.entity.User;
import com.tuitionmanagement.app.domain.enums.ClassLevel;
import com.tuitionmanagement.app.domain.enums.RoleName;

public record AuthUserResponse(
        Long id,
        String fullName,
        String email,
        RoleName role,
        ClassLevel classLevel
) {

    public static AuthUserResponse from(User user) {
        ClassLevel classLevel = user.getSchoolClass() == null ? null : user.getSchoolClass().getClassLevel();

        return new AuthUserResponse(
                user.getId(),
                user.getFullName(),
                user.getEmail(),
                user.getRole(),
                classLevel
        );
    }
}
