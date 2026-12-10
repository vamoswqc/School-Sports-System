package com.sports.modules.match.controller;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.sports.common.result.Result;
import com.sports.common.result.ResultCode;
import com.sports.common.exception.BusinessException;
import com.sports.modules.event.service.EventAccess;
import com.sports.modules.match.entity.SportMatch;
import com.sports.modules.match.service.SportMatchService;
import com.sports.modules.match.service.MatchPlanningService;
import com.sports.modules.match.vo.SportMatchVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

/**
 * 对阵管理 Controller
 *
 * @author sports
 */
@Tag(name = "对阵管理", description = "球类项目的双方对阵与比分")
@RestController
@RequestMapping("/api/matches")
@RequiredArgsConstructor
public class SportMatchController {

    private final SportMatchService sportMatchService;
    private final MatchPlanningService planning;
    private final EventAccess eventAccess;
    private final com.sports.modules.sportitem.service.ProjectCoachAccess projectCoaches;
    private final org.springframework.jdbc.core.JdbcTemplate jdbcTemplate;

    public record MatchRoster(int pending, java.util.List<com.sports.modules.sportitem.service.ProjectCoachAccess.Participant> participants) {}

    @Operation(summary = "获取项目对阵可选参赛名单与待审数")
    @GetMapping("/roster")
    @PreAuthorize("hasAnyRole('EVENT_ADMIN', 'TEACHER')")
    public Result<MatchRoster> roster(@RequestParam Long eventId, @RequestParam Long sportItemId) {
        eventAccess.requireVisible(eventId);
        projectCoaches.requireAssigned(sportItemId);
        Long pending = jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM registration
                WHERE event_id=? AND sport_item_id=? AND status=1 AND is_deleted=0
                """, Long.class, eventId, sportItemId);
        return Result.success(new MatchRoster(pending == null ? 0 : pending.intValue(), projectCoaches.participants(sportItemId)));
    }

    @Operation(summary = "分页查询对阵")
    @GetMapping
    @PreAuthorize("hasAnyRole('EVENT_ADMIN', 'TEACHER')")
    public Result<IPage<SportMatchVO>> pageMatches(
            @RequestParam(defaultValue = "1") Integer current,
            @RequestParam(defaultValue = "10") Integer size,
            @RequestParam(required = false) Long eventId,
            @RequestParam(required = false) Long sportItemId,
            @RequestParam(required = false) Long scheduleId,
            @RequestParam(required = false) Integer roundNo,
            @RequestParam(required = false) Integer status) {
        return Result.success(sportMatchService.pageMatches(current, size, eventId, sportItemId, scheduleId, roundNo, status));
    }

    @GetMapping("/planning")
    @PreAuthorize("hasAnyRole('EVENT_ADMIN', 'TEACHER')")
    public Result<IPage<MatchPlanningService.RoundRow>> planning(
            @RequestParam(defaultValue = "1") int current, @RequestParam(defaultValue = "10") int size,
            @RequestParam(required = false) Long eventId, @RequestParam(required = false) Long sportItemId,
            @RequestParam(required = false) Integer roundNo, @RequestParam(required = false) String state) {
        return Result.success(planning.list(current, size, eventId, sportItemId, roundNo, state));
    }

    @PutMapping("/publication")
    @PreAuthorize("hasRole('TEACHER')")
    public Result<Void> changePublication(@RequestParam Long eventId, @RequestParam Long sportItemId,
                                          @RequestParam int roundNo, @RequestParam boolean published) {
        sportMatchService.changePublication(eventId, sportItemId, roundNo, published);
        return Result.success();
    }

    @Operation(summary = "获取对阵详情")
    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('EVENT_ADMIN', 'TEACHER')")
    public Result<SportMatch> getById(@PathVariable Long id) {
        SportMatch match = sportMatchService.getById(id);
        if (match == null) {
            throw new BusinessException(ResultCode.NOT_FOUND);
        }
        eventAccess.requireCompetitionOperator(eventAccess.requireVisible(match.getEventId()));
        projectCoaches.requireAssigned(match.getSportItemId());
        return Result.success(match);
    }

    @Operation(summary = "新增对阵")
    @PostMapping
    @PreAuthorize("hasRole('TEACHER')")
    public Result<Long> create(@Valid @RequestBody SportMatch match) {
        sportMatchService.saveMatch(match);
        return Result.success(match.getId());
    }

    @PostMapping("/generate")
    @PreAuthorize("hasRole('TEACHER')")
    public Result<Integer> generate(@RequestParam Long scheduleId) {
        return Result.success(sportMatchService.generateMatches(scheduleId));
    }

    @Operation(summary = "修改对阵")
    @PutMapping("/{id}")
    @PreAuthorize("hasRole('TEACHER')")
    public Result<Void> update(@PathVariable Long id, @Valid @RequestBody SportMatch match) {
        match.setId(id);
        sportMatchService.updateMatch(match);
        return Result.success();
    }

    @Operation(summary = "删除对阵")
    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('TEACHER')")
    public Result<Void> delete(@PathVariable Long id) {
        sportMatchService.deleteMatch(id);
        return Result.success();
    }
}
