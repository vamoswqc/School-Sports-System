package com.sports.modules.schedule.controller;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.sports.common.result.Result;
import com.sports.modules.schedule.entity.Schedule;
import com.sports.modules.schedule.dto.ScheduleQueryDTO;
import com.sports.modules.match.service.SportMatchService;
import com.sports.modules.match.vo.PublishedMatchVO;
import com.sports.modules.schedule.dto.AutoScheduleDTO;
import com.sports.modules.schedule.dto.ScheduleParticipantScoreDTO;
import com.sports.modules.schedule.service.AutoScheduleService;
import com.sports.modules.schedule.service.ScheduleParticipantService;
import com.sports.modules.schedule.service.ScheduleService;
import com.sports.modules.schedule.vo.AutoScheduleResultVO;
import com.sports.modules.schedule.vo.ScheduleParticipantVO;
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
    private final AutoScheduleService autoScheduleService;
    private final ScheduleParticipantService participantService;
    private final SportMatchService matches;
    private final com.sports.modules.sportitem.service.ProjectCoachAccess projectCoaches;

    @Operation(summary = "获取可选执裁裁判（体育学院/体育部教师）")
    @GetMapping("/coaches")
    @PreAuthorize("hasRole('EVENT_ADMIN')")
    public Result<List<com.sports.modules.sportitem.service.ProjectCoachAccess.Coach>> coaches() {
        return Result.success(projectCoaches.coaches());
    }

    @Operation(summary = "一键自动排赛程与首轮对阵")
    @PostMapping("/auto-arrange")
    @PreAuthorize("hasRole('EVENT_ADMIN')")
    public Result<AutoScheduleResultVO> autoArrange(@Valid @RequestBody AutoScheduleDTO dto) {
        return Result.success(autoScheduleService.autoArrange(dto));
    }

    @Operation(summary = "发布或撤回赛程")
    @PutMapping("/publication")
    @PreAuthorize("hasRole('EVENT_ADMIN')")
    public Result<Void> changePublication(
            @RequestParam Long eventId,
            @RequestParam(required = false) Long sportItemId,
            @RequestParam(required = false) Long scheduleId,
            @RequestParam boolean published) {
        scheduleService.changePublication(eventId, sportItemId, scheduleId, published);
        return Result.success();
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

    @Operation(summary = "查看多方/分组赛程参赛名单与本场成绩")
    @GetMapping("/{id}/participants")
    public Result<List<ScheduleParticipantVO>> participants(@PathVariable Long id) {
        return Result.success(participantService.listParticipants(id));
    }

    @Operation(summary = "保存多方/分组赛程本场成绩并同步项目总成绩")
    @PutMapping("/{id}/participant-scores")
    @PreAuthorize("hasRole('TEACHER')")
    public Result<Void> saveParticipantScores(
            @PathVariable Long id,
            @Valid @RequestBody List<ScheduleParticipantScoreDTO> scores) {
        participantService.saveBatchScores(id, scores);
        return Result.success();
    }

    @Operation(summary = "创建赛程")
    @PostMapping
    @PreAuthorize("hasRole('EVENT_ADMIN')")
    public Result<Long> create(@Valid @RequestBody Schedule schedule) {
        scheduleService.saveSchedule(schedule);
        return Result.success(schedule.getId());
    }

    @Operation(summary = "更新赛程")
    @PutMapping("/{id}")
    @PreAuthorize("hasRole('EVENT_ADMIN')")
    public Result<Void> update(@PathVariable Long id, @Valid @RequestBody Schedule schedule) {
        scheduleService.updateSchedule(id, schedule);
        return Result.success();
    }

    @Operation(summary = "删除赛程")
    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('EVENT_ADMIN')")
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
