package com.sports.modules.result.controller;

import com.sports.common.result.Result;
import com.sports.modules.result.service.SchoolRecordService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api/school-records")
@RequiredArgsConstructor
public class SchoolRecordController {
    private final SchoolRecordService service;

    public record Submission(@NotNull Long resultId, @NotNull LocalDate achievedOn) {}

    @GetMapping
    @PreAuthorize("hasAnyRole('STUDENT', 'TEACHER', 'EVENT_ADMIN', 'SUPER_ADMIN')")
    public Result<List<SchoolRecordService.RecordRow>> list() {
        return Result.success(service.publishedRecords());
    }

    @GetMapping("/manage")
    @PreAuthorize("hasAnyRole('TEACHER', 'EVENT_ADMIN')")
    public Result<List<SchoolRecordService.RecordRow>> manage() {
        return Result.success(service.managementRecords());
    }

    @PostMapping
    @PreAuthorize("hasRole('TEACHER')")
    public Result<Void> submit(@RequestBody @Valid Submission request) {
        service.submit(request.resultId(), request.achievedOn());
        return Result.success();
    }

    @PutMapping("/{resultId}/review")
    @PreAuthorize("hasRole('EVENT_ADMIN')")
    public Result<Void> review(@PathVariable Long resultId, @RequestParam boolean approved) {
        service.review(resultId, approved);
        return Result.success();
    }
}
