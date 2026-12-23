package com.tuitionmanagement.app.controller;

import com.tuitionmanagement.app.domain.enums.ClassLevel;
import com.tuitionmanagement.app.dto.common.PageResponse;
import com.tuitionmanagement.app.dto.teacher.CreateStudentRequest;
import com.tuitionmanagement.app.dto.teacher.StudentManagementResponse;
import com.tuitionmanagement.app.service.TeacherStudentService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;
import java.util.List;

@Validated
@RestController
@RequestMapping("/api/teachers/students")
@PreAuthorize("hasRole('TEACHER')")
@RequiredArgsConstructor
public class TeacherStudentController {

    private final TeacherStudentService teacherStudentService;

    @PostMapping
    public ResponseEntity<StudentManagementResponse> createStudent(
            @Valid @RequestBody CreateStudentRequest request
    ) {
        StudentManagementResponse response = teacherStudentService.createStudent(request);

        return ResponseEntity
                .created(URI.create("/api/teachers/students/" + response.id()))
                .body(response);
    }

    @DeleteMapping("/{studentId}")
    public ResponseEntity<Void> removeStudent(@PathVariable @Min(1) Long studentId) {
        teacherStudentService.removeStudent(studentId);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/class-9")
    public List<StudentManagementResponse> listClassNineStudents() {
        return teacherStudentService.listStudentsByClass(ClassLevel.CLASS_9);
    }

    @GetMapping("/class-10")
    public List<StudentManagementResponse> listClassTenStudents() {
        return teacherStudentService.listStudentsByClass(ClassLevel.CLASS_10);
    }

    @GetMapping("/search")
    public List<StudentManagementResponse> searchStudents(@RequestParam @NotBlank String name) {
        return teacherStudentService.searchStudentsByName(name);
    }

    @GetMapping("/paged")
    public PageResponse<StudentManagementResponse> listStudentsPaged(
            @RequestParam(required = false) ClassLevel classLevel,
            @RequestParam(required = false) String search,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        return teacherStudentService.listStudentsPaged(classLevel, search, page, size);
    }
}
