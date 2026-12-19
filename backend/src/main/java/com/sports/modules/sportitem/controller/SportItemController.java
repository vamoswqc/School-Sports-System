package com.sports.modules.sportitem.controller;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.sports.common.exception.BusinessException;
import com.sports.common.result.Result;
import com.sports.common.result.ResultCode;
import com.sports.modules.sportitem.entity.SportItem;
import com.sports.modules.event.service.EventAccess;
import com.sports.modules.event.entity.Event;
import com.sports.security.util.SecurityUtils;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.jdbc.core.JdbcTemplate;
import java.util.Objects;
import com.sports.modules.sportitem.service.SportItemService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * 运动项目 Controller
 *
 * @author sports
 */
@Tag(name = "运动项目管理", description = "运动项目的增删改查")
@RestController
@RequestMapping("/api/sport-items")
@RequiredArgsConstructor
public class SportItemController {

    private final SportItemService sportItemService;
    private final EventAccess eventAccess;
    private final JdbcTemplate jdbcTemplate;
    private final com.sports.modules.sportitem.service.ProjectCoachAccess projectCoaches;

    public record CoachAssignment(Long responsibleCoachId) {}

    @Operation(summary = "获取可指派的项目负责人教师列表")
    @GetMapping("/coaches")
    @PreAuthorize("hasRole('EVENT_ADMIN')")
    public Result<List<com.sports.modules.sportitem.service.ProjectCoachAccess.Coach>> coaches() {
        return Result.success(projectCoaches.coaches());
    }

    @Operation(summary = "分页查询运动项目")
    @GetMapping
    public Result<IPage<SportItem>> pageItems(
            @RequestParam(defaultValue = "1") Integer current,
            @RequestParam(defaultValue = "10") Integer size,
            @RequestParam(required = false) Long eventId,
            @RequestParam(required = false) String type,
            @RequestParam(required = false) Integer status,
            @RequestParam(required = false) String name) {
        return Result.success(sportItemService.pageItems(current, size, eventId, type, status, name));
    }

    @Operation(summary = "根据赛事ID获取项目列表")
    @GetMapping("/event/{eventId}")
    public Result<List<SportItem>> getByEventId(@PathVariable Long eventId,
            @RequestParam(defaultValue = "false") boolean includeInactive) {
        return Result.success(sportItemService.getByEventId(eventId, includeInactive));
    }

    @Operation(summary = "获取项目详情")
    @GetMapping("/{id}")
    public Result<SportItem> getById(@PathVariable Long id) {
        SportItem item = sportItemService.getById(id);
        if (item == null) {
            throw new BusinessException(ResultCode.SPORT_ITEM_NOT_FOUND);
        }
        eventAccess.requireVisible(item.getEventId());
        if (!SecurityUtils.isAdmin() && !Integer.valueOf(1).equals(item.getStatus())) {
            throw new BusinessException(ResultCode.NOT_FOUND);
        }
        item.setResponsibleCoachName(projectCoaches.coachName(item.getResponsibleCoachId()));
        return Result.success(item);
    }

    @Operation(summary = "创建运动项目")
    @PostMapping
    @Transactional(rollbackFor = Exception.class)
    @PreAuthorize("hasRole('EVENT_ADMIN')")
    public Result<Long> create(@Valid @RequestBody SportItem sportItem) {
        // 设置默认值
        if (sportItem.getStatus() == null) {
            sportItem.setStatus(1);
        }
        Event event = requireEditable(sportItem.getEventId());
        validateItem(sportItem);
        Long coachId = sportItem.getResponsibleCoachId();
        sportItem.setId(null);
        sportItem.setResponsibleCoachId(null);
        validateCollegeQuota(sportItem, event);
        sportItem.setCurrentParticipants(0);
        sportItemService.save(sportItem);
        if (coachId != null) {
            projectCoaches.assign(sportItem.getId(), coachId);
        }
        return Result.success(sportItem.getId());
    }

    @Operation(summary = "更新运动项目")
    @PutMapping("/{id}")
    @Transactional(rollbackFor = Exception.class)
    @PreAuthorize("hasRole('EVENT_ADMIN')")
    public Result<Void> update(@PathVariable Long id, @Valid @RequestBody SportItem sportItem) {
        SportItem existing = sportItemService.getById(id);
        if (existing == null) {
            throw new BusinessException(ResultCode.SPORT_ITEM_NOT_FOUND);
        }
        Event event = requireEditable(existing.getEventId());
        existing = lockItem(id);
        if (!Objects.equals(existing.getEventId(), sportItem.getEventId())) {
            throw new BusinessException("不可更换项目所属赛事");
        }
        validateItem(sportItem);
        if (sportItem.getMaxPerCollege() == null) sportItem.setMaxPerCollege(existing.getMaxPerCollege());
        if (sportItem.getCompetitionFormat() == null) sportItem.setCompetitionFormat(existing.getCompetitionFormat());
        if (sportItem.getRequiresMatch() == null) sportItem.setRequiresMatch(existing.getRequiresMatch());
        validateFormatCompatibility(sportItem);
        if (sportItem.needsMatch() != existing.needsMatch()
                && jdbcTemplate.queryForObject("SELECT COUNT(*) FROM schedule WHERE sport_item_id=? AND is_deleted=0",
                Long.class, id) > 0) {
            throw new BusinessException("已有赛程时不能更换对阵方式");
        }
        Long coachId = sportItem.getResponsibleCoachId();
        sportItem.setId(id);
        sportItem.setResponsibleCoachId(existing.getResponsibleCoachId());
        validateCollegeQuota(sportItem, event);
        if (sportItem.getMaxParticipants() != null && sportItem.getMaxParticipants() > 0
                && sportItem.getMaxParticipants() < existing.getCurrentParticipants()) {
            throw new BusinessException("报名上限不能低于当前报名人数");
        }
        Long registrations = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM registration WHERE sport_item_id=? AND is_deleted=0", Long.class, id);
        if (registrations != null && registrations > 0
                && (!Objects.equals(existing.getParticipationMode(), sportItem.getParticipationMode())
                || !Objects.equals(existing.getMinTeamSize(), sportItem.getMinTeamSize())
                || !Objects.equals(existing.getMaxTeamSize(), sportItem.getMaxTeamSize())
                || !Objects.equals(existing.getScoreType(), sportItem.getScoreType())
                || !Objects.equals(existing.getScoreUnit(), sportItem.getScoreUnit())
                || !Objects.equals(existing.getSortRule(), sportItem.getSortRule()))) {
            throw new BusinessException("已有报名的项目不能更换参赛形式、队伍人数或计分规则");
        }
        sportItem.setCurrentParticipants(null);
        sportItemService.updateById(sportItem);
        projectCoaches.assign(id, coachId);
        return Result.success();
    }

    @Operation(summary = "指派或改派项目负责人")
    @PutMapping("/{id}/responsible-coach")
    @Transactional(rollbackFor = Exception.class)
    @PreAuthorize("hasRole('EVENT_ADMIN')")
    public Result<Void> assignResponsibleCoach(@PathVariable Long id, @RequestBody CoachAssignment assignment) {
        SportItem existing = sportItemService.getById(id);
        if (existing == null) {
            throw new BusinessException(ResultCode.SPORT_ITEM_NOT_FOUND);
        }
        Event event = eventAccess.lock(existing.getEventId());
        if (event.getStatus() == EventAccess.ENDED || event.getStatus() == EventAccess.CANCELLED) {
            throw new BusinessException("已结束或已取消的赛事不能改派项目负责人");
        }
        lockItem(id);
        projectCoaches.assign(id, assignment == null ? null : assignment.responsibleCoachId());
        return Result.success();
    }

    @Operation(summary = "删除运动项目")
    @DeleteMapping("/{id}")
    @Transactional(rollbackFor = Exception.class)
    @PreAuthorize("hasRole('EVENT_ADMIN')")
    public Result<Void> delete(@PathVariable Long id) {
        SportItem existing = sportItemService.getById(id);
        if (existing == null) {
            throw new BusinessException(ResultCode.SPORT_ITEM_NOT_FOUND);
        }
        requireEditable(existing.getEventId());
        for (String table : List.of("registration", "schedule", "sport_match", "result")) {
            Long count = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM " + table
                    + " WHERE sport_item_id=? AND is_deleted=0", Long.class, id);
            if (count != null && count > 0) {
                throw new BusinessException("已有报名、赛程、对阵或成绩的项目不能删除，可停用项目");
            }
        }
        sportItemService.removeById(id);
        return Result.success();
    }

    @Operation(summary = "切换项目状态")
    @PostMapping("/{id}/toggle-status")
    @Transactional(rollbackFor = Exception.class)
    @PreAuthorize("hasRole('EVENT_ADMIN')")
    public Result<Void> toggleStatus(@PathVariable Long id) {
        SportItem item = sportItemService.getById(id);
        if (item == null) {
            throw new BusinessException(ResultCode.SPORT_ITEM_NOT_FOUND);
        }
        requireEditable(item.getEventId());
        item = lockItem(id);
        item.setStatus(item.getStatus() == 1 ? 0 : 1);
        sportItemService.updateById(item);
        return Result.success();
    }

    private SportItem lockItem(Long id) {
        SportItem item = sportItemService.getOne(new LambdaQueryWrapper<SportItem>()
                .eq(SportItem::getId, id).last("FOR UPDATE"));
        if (item == null) {
            throw new BusinessException(ResultCode.SPORT_ITEM_NOT_FOUND);
        }
        return item;
    }

    private Event requireEditable(Long eventId) {
        Event event = eventAccess.lock(eventId);
        if (event.getStatus() != EventAccess.DRAFT && event.getStatus() != EventAccess.REGISTRATION) {
            throw new BusinessException("只能在草稿或报名阶段调整运动项目");
        }
        return event;
    }

    private void validateCollegeQuota(SportItem item, Event event) {
        int limit = item.getMaxPerCollege() == null ? 0 : item.getMaxPerCollege();
        if (limit < 0 || limit > 1000 || (limit > 0 && !EventAccess.COLLEGE.equals(event.getParticipationScope()))) {
            throw new BusinessException("每学院名额只适用于学院代表赛，范围为 0 至 1000");
        }
        if (item.getMaxParticipants() != null && item.getMaxParticipants() > 0 && limit > item.getMaxParticipants()) {
            throw new BusinessException("每学院上限不能超过项目总上限");
        }
        if (limit > 0 && item.getId() != null) {
            Long occupied = jdbcTemplate.queryForObject("""
                    SELECT COALESCE(MAX(t.occupied), 0) FROM (
                        SELECT COUNT(*) AS occupied FROM registration WHERE sport_item_id=? AND college_id IS NOT NULL
                          AND status IN (1,2) AND is_deleted=0 GROUP BY college_id
                    ) t
                    """, Long.class, item.getId());
            if (occupied != null && limit < occupied) throw new BusinessException("每学院上限不能低于已占用名额");
        }
        item.setMaxPerCollege(limit);
    }

    private void validateItem(SportItem item) {
        if (item.getParticipationMode() == null) {
            item.setParticipationMode("INDIVIDUAL");
        }
        if (!List.of("INDIVIDUAL", "TEAM").contains(item.getParticipationMode())) {
            throw new BusinessException("请选择个人或团队项目");
        }
        if ("INDIVIDUAL".equals(item.getParticipationMode())) {
            item.setMinTeamSize(1);
            item.setMaxTeamSize(1);
        } else if (item.getMinTeamSize() == null || item.getMaxTeamSize() == null
                || item.getMinTeamSize() < 2 || item.getMinTeamSize() > item.getMaxTeamSize()
                || item.getMaxTeamSize() > 50) {
            throw new BusinessException("每队人数须在2至50人之间，下限不能大于上限");
        }
        if (!List.of("TIME", "DISTANCE", "SCORE", "WIN_LOSS").contains(
                Objects.toString(item.getScoreType(), "SCORE"))) {
            throw new BusinessException("请选择有效的成绩方式");
        }
        if (item.getScoreType() == null) {
            item.setScoreType("SCORE");
        }
        if (!List.of("ASC", "DESC").contains(Objects.toString(item.getSortRule(), "DESC"))) {
            throw new BusinessException("请选择有效的排序方式");
        }
        if ("TIME".equals(item.getScoreType())) {
            item.setSortRule("ASC");
        } else if (item.getSortRule() == null) {
            item.setSortRule("DESC");
        }
        if (item.getCompetitionFormat() != null && !item.getCompetitionFormat().isBlank()) {
            String fmt = item.getCompetitionFormat().trim().toUpperCase();
            if (!List.of("RANKING", "MULTI_PARTY", "KNOCKOUT", "ROUND_ROBIN").contains(fmt)) {
                throw new BusinessException("请选择有效的比赛赛制");
            }
            item.setCompetitionFormat(fmt);
            item.setRequiresMatch("KNOCKOUT".equals(fmt) || "ROUND_ROBIN".equals(fmt));
        } else {
            item.setCompetitionFormat(null);
        }
        validateFormatCompatibility(item);
        if (item.getName() == null || item.getName().isBlank() || item.getName().length() > 100
                || !List.of("TRACK", "FIELD", "BALL", "WATER", "SWIMMING", "OTHER").contains(item.getType() == null ? "" : item.getType())
                || (item.getMaxParticipants() != null && item.getMaxParticipants() < 0)) {
            throw new BusinessException("请填写有效的项目名称、分类和报名上限");
        }
    }

    private void validateFormatCompatibility(SportItem item) {
        if (item.getCompetitionFormat() == null || item.getCompetitionFormat().isBlank()) return;
        boolean againstFormat = "KNOCKOUT".equals(item.getCompetitionFormat()) || "ROUND_ROBIN".equals(item.getCompetitionFormat());
        if (againstFormat && !"WIN_LOSS".equals(item.getScoreType())) {
            throw new BusinessException("淘汰赛和单循环赛的成绩类型必须为“胜负”");
        }
        if (!againstFormat && "WIN_LOSS".equals(item.getScoreType())) {
            throw new BusinessException("“胜负”成绩类型仅适用于淘汰赛或单循环赛，请先调整赛制或成绩类型");
        }
    }
}
