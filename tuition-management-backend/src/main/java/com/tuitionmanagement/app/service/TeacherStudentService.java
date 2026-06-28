package com.tuitionmanagement.app.service;

import com.tuitionmanagement.app.domain.enums.ClassLevel;
import com.tuitionmanagement.app.dto.teacher.CreateStudentRequest;
import com.tuitionmanagement.app.dto.teacher.StudentManagementResponse;

import java.util.List;

public interface TeacherStudentService {

    StudentManagementResponse createStudent(CreateStudentRequest request);

    void removeStudent(Long studentId);

    List<StudentManagementResponse> listStudentsByClass(ClassLevel classLevel);

    List<StudentManagementResponse> searchStudentsByName(String name);
}
