package com.tuitionmanagement.app.repository;

import com.tuitionmanagement.app.domain.entity.User;
import com.tuitionmanagement.app.domain.enums.ClassLevel;
import com.tuitionmanagement.app.domain.enums.RoleName;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface UserRepository extends JpaRepository<User, Long> {

    @EntityGraph(attributePaths = "schoolClass")
    Optional<User> findByEmail(String email);

    boolean existsByEmail(String email);

    List<User> findByRole(RoleName role);

    List<User> findByRoleAndSchoolClassId(RoleName role, Long schoolClassId);

    @EntityGraph(attributePaths = "schoolClass")
    List<User> findByRoleAndEnabledTrueAndSchoolClassClassLevelOrderByFullNameAsc(
            RoleName role,
            ClassLevel classLevel
    );

    @EntityGraph(attributePaths = "schoolClass")
    List<User> findByRoleAndEnabledTrueAndFullNameContainingIgnoreCaseOrderByFullNameAsc(
            RoleName role,
            String fullName
    );

    @EntityGraph(attributePaths = "schoolClass")
    Optional<User> findByIdAndRole(Long id, RoleName role);
}
