package com.tuitionmanagement.app.repository;

import com.tuitionmanagement.app.domain.entity.User;
import com.tuitionmanagement.app.domain.enums.ClassLevel;
import com.tuitionmanagement.app.domain.enums.RoleName;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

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
    @Query(
            value = """
                    select u
                    from User u
                    where u.role = :role
                      and u.enabled = true
                      and (:classLevel is null or u.schoolClass.classLevel = :classLevel)
                      and (:search is null or lower(u.fullName) like lower(concat('%', :search, '%')))
                    """,
            countQuery = """
                    select count(u)
                    from User u
                    where u.role = :role
                      and u.enabled = true
                      and (:classLevel is null or u.schoolClass.classLevel = :classLevel)
                      and (:search is null or lower(u.fullName) like lower(concat('%', :search, '%')))
                    """
    )
    Page<User> findActiveStudentsPaged(
            @Param("role") RoleName role,
            @Param("classLevel") ClassLevel classLevel,
            @Param("search") String search,
            Pageable pageable
    );

    @Query("""
            select u.schoolClass.classLevel as classLevel, count(u) as total
            from User u
            where u.role = :role
              and u.enabled = true
              and u.schoolClass is not null
            group by u.schoolClass.classLevel
            """)
    List<ClassStudentCountView> countActiveStudentsByClass(@Param("role") RoleName role);

    long countByRoleAndEnabledTrueAndSchoolClassClassLevel(RoleName role, ClassLevel classLevel);

    @EntityGraph(attributePaths = "schoolClass")
    Optional<User> findByIdAndRole(Long id, RoleName role);
}
