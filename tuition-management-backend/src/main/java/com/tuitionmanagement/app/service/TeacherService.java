package com.tuitionmanagement.app.service;

import com.tuitionmanagement.app.domain.entity.User;

import java.util.List;

public interface TeacherService {

    User createTeacher(User teacher);

    User getTeacher(Long teacherId);

    List<User> listTeachers();
}
