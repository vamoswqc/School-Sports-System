package com.sports.modules.system.controller;

import com.sports.common.result.Result;
import com.sports.modules.system.dto.UserDTO;
import com.sports.modules.system.service.CollegeDirectory;
import com.sports.modules.system.service.SysUserService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/colleges")
@RequiredArgsConstructor
public class CollegeController {
    public record CollegeForm(@NotBlank(message = "请输入学院名称") @Size(max = 100) String name) {}
    public record ResponsibleTeacher(@NotNull Long teacherId) {}

    private final CollegeDirectory colleges;
    private final SysUserService users;

    @GetMapping
    public Result<List<CollegeDirectory.Entry>> list() {
        return Result.success(colleges.list());
    }

    @GetMapping("/management")
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    public Result<List<CollegeDirectory.ManagedEntry>> listForManagement() {
        return Result.success(colleges.listForManagement());
    }

    @GetMapping("/{id}/eligible-teachers")
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    public Result<List<CollegeDirectory.TeacherAccount>> eligibleTeachers(@PathVariable Long id) {
        return Result.success(colleges.eligibleTeachers(id));
    }

    @PostMapping
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    public Result<Void> create(@Valid @RequestBody CollegeForm form) {
        colleges.create(form.name());
        return Result.success();
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    public Result<Void> rename(@PathVariable Long id, @Valid @RequestBody CollegeForm form) {
        colleges.rename(id, form.name());
        return Result.success();
    }

    @PutMapping("/{id}/responsible-teacher")
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    public Result<Void> assign(@PathVariable Long id, @Valid @RequestBody ResponsibleTeacher form) {
        colleges.assignResponsibleTeacher(id, form.teacherId());
        return Result.success();
    }

    @PostMapping("/{id}/responsible-teacher")
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    public Result<Long> createAndAssign(@PathVariable Long id, @Valid @RequestBody UserDTO form) {
        return Result.success(users.createCollegeResponsibleTeacher(id, form));
    }

    @DeleteMapping("/{id}/responsible-teacher/{teacherId}")
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    public Result<Void> clear(@PathVariable Long id, @PathVariable Long teacherId) {
        colleges.clearResponsibleTeacher(id, teacherId);
        return Result.success();
    }
}
