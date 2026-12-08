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
@PreAuthorize("hasRole('ADMIN')")
public class SportMatchController {

    private final SportMatchService sportMatchService;
    private final MatchPlanningService planning;
    private final EventAccess eventAccess;

    @Operation(summary = "分页查询对阵")
    @GetMapping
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
    public Result<IPage<MatchPlanningService.RoundRow>> planning(
            @RequestParam(defaultValue = "1") int current, @RequestParam(defaultValue = "10") int size,
            @RequestParam(required = false) Long eventId, @RequestParam(required = false) Long sportItemId,
            @RequestParam(required = false) Integer roundNo, @RequestParam(required = false) String state) {
        return Result.success(planning.list(current, size, eventId, sportItemId, roundNo, state));
    }

    @PutMapping("/publication")
    public Result<Void> changePublication(@RequestParam Long eventId, @RequestParam Long sportItemId,
                                          @RequestParam int roundNo, @RequestParam boolean published) {
        sportMatchService.changePublication(eventId, sportItemId, roundNo, published);
        return Result.success();
    }

    @Operation(summary = "获取对阵详情")
    @GetMapping("/{id}")
    public Result<SportMatch> getById(@PathVariable Long id) {
        SportMatch match = sportMatchService.getById(id);
        if (match == null) {
            throw new BusinessException(ResultCode.NOT_FOUND);
        }
        eventAccess.requireCompetitionOperator(eventAccess.requireVisible(match.getEventId()));
        return Result.success(match);
    }

    @Operation(summary = "新增对阵")
    @PostMapping
    public Result<Long> create(@Valid @RequestBody SportMatch match) {
        sportMatchService.saveMatch(match);
        return Result.success(match.getId());
    }

    @PostMapping("/generate")
    public Result<Integer> generate(@RequestParam Long scheduleId) {
        return Result.success(sportMatchService.generateMatches(scheduleId));
    }

    @Operation(summary = "修改对阵")
    @PutMapping("/{id}")
    public Result<Void> update(@PathVariable Long id, @Valid @RequestBody SportMatch match) {
        match.setId(id);
        sportMatchService.updateMatch(match);
        return Result.success();
    }

    @Operation(summary = "删除对阵")
    @DeleteMapping("/{id}")
    public Result<Void> delete(@PathVariable Long id) {
        sportMatchService.deleteMatch(id);
        return Result.success();
    }
}
