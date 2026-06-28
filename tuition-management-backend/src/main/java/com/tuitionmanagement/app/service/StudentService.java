package com.tuitionmanagement.app.service;

import com.tuitionmanagement.app.domain.entity.User;

import java.util.List;

public interface StudentService {

    User createStudent(User student);

    User updateStudent(Long studentId, User student);

    User getStudent(Long studentId);

    List<User> listStudents();

    List<User> listStudentsByClass(Long schoolClassId);

    void deactivateStudent(Long studentId);
}
