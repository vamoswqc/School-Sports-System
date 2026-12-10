package com.sports.modules.schedule.controller;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.sports.common.result.Result;
import com.sports.modules.schedule.entity.Schedule;
import com.sports.modules.schedule.dto.ScheduleQueryDTO;
import com.sports.modules.match.service.SportMatchService;
import com.sports.modules.match.vo.PublishedMatchVO;
import com.sports.modules.schedule.service.ScheduleService;
import com.sports.modules.schedule.vo.ScheduleVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * 赛程 Controller
 *
 * @author sports
 */
@Tag(name = "赛程管理", description = "赛程的增删改查")
@RestController
@RequestMapping("/api/schedules")
@RequiredArgsConstructor
public class ScheduleController {

    private final ScheduleService scheduleService;
    private final SportMatchService matches;
    private final com.sports.modules.sportitem.service.ProjectCoachAccess projectCoaches;

    @GetMapping("/coaches")
    @PreAuthorize("hasRole('EVENT_ADMIN')")
    public Result<List<com.sports.modules.sportitem.service.ProjectCoachAccess.Coach>> coaches() {
        return Result.success(projectCoaches.coaches());
    }

    @Operation(summary = "分页查询赛程")
    @GetMapping
    public Result<IPage<ScheduleVO>> pageSchedules(ScheduleQueryDTO query) {
        return Result.success(scheduleService.pageSchedulesVO(query));
    }

    @Operation(summary = "获取赛程详情")
    @GetMapping("/{id}")
    public Result<Schedule> getById(@PathVariable Long id) {
        return Result.success(scheduleService.getVisibleSchedule(id));
    }

    @GetMapping("/{id}/published-matches")
    public Result<List<PublishedMatchVO>> publishedMatches(@PathVariable Long id) {
        return Result.success(matches.publishedForSchedule(id));
    }

    @Operation(summary = "创建赛程")
    @PostMapping
    @PreAuthorize("hasRole('TEACHER')")
    public Result<Long> create(@Valid @RequestBody Schedule schedule) {
        scheduleService.saveSchedule(schedule);
        return Result.success(schedule.getId());
    }

    @Operation(summary = "更新赛程")
    @PutMapping("/{id}")
    @PreAuthorize("hasRole('TEACHER')")
    public Result<Void> update(@PathVariable Long id, @Valid @RequestBody Schedule schedule) {
        scheduleService.updateSchedule(id, schedule);
        return Result.success();
    }

    @Operation(summary = "删除赛程")
    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('TEACHER')")
    public Result<Void> delete(@PathVariable Long id) {
        scheduleService.deleteSchedule(id);
        return Result.success();
    }

    @Operation(summary = "开始比赛")
    @PostMapping("/{id}/start")
    @PreAuthorize("hasRole('TEACHER')")
    public Result<Void> startMatch(@PathVariable Long id) {
        scheduleService.startMatch(id);
        return Result.success();
    }

    @Operation(summary = "完成比赛")
    @PostMapping("/{id}/complete")
    @PreAuthorize("hasRole('TEACHER')")
    public Result<Void> completeMatch(@PathVariable Long id) {
        scheduleService.completeMatch(id);
        return Result.success();
    }
}
