package com.tuitionmanagement.app.repository;

import com.tuitionmanagement.app.domain.entity.SchoolClass;
import com.tuitionmanagement.app.domain.enums.ClassLevel;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface SchoolClassRepository extends JpaRepository<SchoolClass, Long> {

    Optional<SchoolClass> findByClassLevel(ClassLevel classLevel);
}
