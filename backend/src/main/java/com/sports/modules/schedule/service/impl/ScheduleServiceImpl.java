package com.sports.modules.schedule.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.sports.common.exception.BusinessException;
import com.sports.common.result.ResultCode;
import com.sports.modules.event.entity.Event;
import com.sports.modules.event.service.EventService;
import com.sports.modules.event.service.EventAccess;
import org.springframework.jdbc.core.JdbcTemplate;
import java.time.format.DateTimeParseException;
import java.util.Objects;
import com.sports.modules.schedule.entity.Schedule;
import com.sports.modules.schedule.dto.ScheduleQueryDTO;
import com.sports.modules.schedule.mapper.ScheduleMapper;
import com.sports.modules.schedule.service.ScheduleService;
import com.sports.modules.schedule.vo.ScheduleVO;
import com.sports.modules.sportitem.entity.SportItem;
import com.sports.modules.sportitem.service.SportItemService;
import com.sports.security.util.SecurityUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.BeanUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDate;

/**
 * 赛程 Service 实现
 *
 * @author sports
 */
@Service
@RequiredArgsConstructor
public class ScheduleServiceImpl extends ServiceImpl<ScheduleMapper, Schedule> implements ScheduleService {

    private final EventService eventService;
    private final EventAccess eventAccess;
    private final JdbcTemplate jdbcTemplate;
    private final SportItemService sportItemService;
    private final com.sports.modules.sportitem.service.ProjectCoachAccess projectCoaches;

    // 状态常量: 1-未开始 2-进行中 3-已结束
    private static final Integer STATUS_PENDING = 1;
    private static final Integer STATUS_ONGOING = 2;
    private static final Integer STATUS_COMPLETED = 3;

    @Override
    public IPage<ScheduleVO> pageSchedulesVO(ScheduleQueryDTO query) {
        if (query.getFromDate() != null && query.getToDate() != null
                && query.getFromDate().isAfter(query.getToDate())) {
            throw new BusinessException("赛程日期范围无效");
        }
        Page<Schedule> page = new Page<>(Objects.requireNonNullElse(query.getCurrent(), 1),
                Objects.requireNonNullElse(query.getSize(), 10));
        LambdaQueryWrapper<Schedule> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(query.getEventId() != null, Schedule::getEventId, query.getEventId())
                .eq(query.getSportItemId() != null, Schedule::getSportItemId, query.getSportItemId())
                .ge(query.getFromDate() != null, Schedule::getMatchDate, query.getFromDate())
                .le(query.getToDate() != null, Schedule::getMatchDate, query.getToDate())
                .like(StringUtils.hasText(query.getLocation()), Schedule::getLocation, query.getLocation());
        if (StringUtils.hasText(query.getMatchDate())) {
            try {
                wrapper.eq(Schedule::getMatchDate, LocalDate.parse(query.getMatchDate().trim()));
            } catch (DateTimeParseException e) {
                throw new BusinessException("比赛日期格式应为 yyyy-MM-dd");
            }
        }
        eventAccess.restrict(wrapper, Schedule::getEventId);
        projectCoaches.restrict(wrapper, Schedule::getSportItemId);
        if (SecurityUtils.isStudent()) {
            wrapper.apply("(schedule.matches_published=1 OR schedule.status IN (2,3) OR NOT EXISTS "
                    + "(SELECT 1 FROM sport_item p WHERE p.id=schedule.sport_item_id AND p.is_deleted=0 AND "
                    + SportItem.MATCH_REQUIRED_SQL + "))");
        }
        wrapper.orderBy(true, !query.isLatestFirst(), Schedule::getMatchDate)
                .orderByAsc(Schedule::getStartTime, Schedule::getId);
        return this.page(page, wrapper).convert(this::convertToVO);
    }

    @Override
    public Schedule getVisibleSchedule(Long id) {
        Schedule schedule = getById(id);
        if (schedule == null) throw new BusinessException(ResultCode.SCHEDULE_NOT_FOUND);
        eventAccess.requireVisible(schedule.getEventId());
        if (SecurityUtils.isTeacher()) projectCoaches.requireAssigned(schedule.getSportItemId());
        SportItem item = sportItemService.getById(schedule.getSportItemId());
        if (SecurityUtils.isStudent() && item != null && item.needsMatch()
                && !Boolean.TRUE.equals(schedule.getMatchesPublished()) && !java.util.List.of(2, 3).contains(schedule.getStatus())) {
            throw new BusinessException(ResultCode.SCHEDULE_NOT_FOUND);
        }
        if (item != null) schedule.setResponsibleCoachId(item.getResponsibleCoachId());
        return schedule;
    }

    private ScheduleVO convertToVO(Schedule schedule) {
        ScheduleVO vo = new ScheduleVO();
        BeanUtils.copyProperties(schedule, vo);
        vo.setMatchesPublished(Boolean.TRUE.equals(schedule.getMatchesPublished()));

        // 获取赛事名称
        if (schedule.getEventId() != null) {
            Event event = eventService.getById(schedule.getEventId());
            if (event != null) {
                vo.setEventName(event.getName());
            }
        }

        // 获取运动项目名称
        if (schedule.getSportItemId() != null) {
            SportItem sportItem = sportItemService.getById(schedule.getSportItemId());
            if (sportItem != null) {
                vo.setSportItemName(sportItem.getName());
                vo.setProjectActive(Integer.valueOf(1).equals(sportItem.getStatus()));
                vo.setMatchRequired(sportItem.needsMatch());
                vo.setResponsibleCoachId(sportItem.getResponsibleCoachId());
                vo.setResponsibleCoachName(projectCoaches.coachName(sportItem.getResponsibleCoachId()));
            }
        }

        return vo;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void saveSchedule(Schedule schedule) {
        Event event = eventAccess.lockActive(schedule.getEventId());
        schedule.setId(null);
        schedule.setStatus(STATUS_PENDING);
        schedule.setRoundNo(roundOf(schedule));
        schedule.setMatchesPublished(false);
        SportItem item = validate(schedule, event);
        projectCoaches.requireAssigned(item.getId());
        if (item.needsMatch()) requireUnpublishedRound(schedule);
        this.save(schedule);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateSchedule(Long id, Schedule schedule) {
        Schedule existing = lockSchedule(id);
        projectCoaches.requireAssigned(existing.getSportItemId());
        if (!STATUS_PENDING.equals(existing.getStatus())
                || !Objects.equals(existing.getEventId(), schedule.getEventId())
                || !Objects.equals(existing.getSportItemId(), schedule.getSportItemId())) {
            throw new BusinessException("只能编辑未开始赛程，赛事和项目不能更换");
        }
        schedule.setRoundNo(Objects.requireNonNullElse(schedule.getRoundNo(), roundOf(existing)));
        if (schedule.getGroupNo() == null) schedule.setGroupNo(existing.getGroupNo());
        if (schedule.getScheduleName() == null) schedule.setScheduleName(existing.getScheduleName());
        boolean hasMatches = matchCount(id) > 0;
        boolean changingRound = !Objects.equals(roundOf(existing), schedule.getRoundNo());
        boolean changingGroup = !Objects.toString(existing.getGroupNo(), "").strip()
                .equals(Objects.toString(schedule.getGroupNo(), "").strip());
        if ((hasMatches || Boolean.TRUE.equals(existing.getMatchesPublished())) && (changingRound || changingGroup)) {
            throw new BusinessException("已有对阵的场次可以改期或换场地，调整轮次或分组前请先处理对阵");
        }
        schedule.setId(id);
        schedule.setStatus(existing.getStatus());
        schedule.setMatchesPublished(existing.getMatchesPublished());
        SportItem item = validate(schedule, eventAccess.lock(existing.getEventId()));
        if (item.needsMatch() && changingRound) requireUnpublishedRound(schedule);
        this.updateById(schedule);
        if (hasMatches) {
            jdbcTemplate.update("UPDATE sport_match SET match_time=?, location=?, round_name=? WHERE schedule_id=? AND is_deleted=0",
                    schedule.getMatchDate().atTime(schedule.getStartTime()), schedule.getLocation(), schedule.getScheduleName(), id);
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteSchedule(Long id) {
        Schedule existing = lockSchedule(id);
        projectCoaches.requireAssigned(existing.getSportItemId());
        if (!STATUS_PENDING.equals(existing.getStatus())) {
            throw new BusinessException("只能删除未开始的赛程");
        }
        requireNoMatches(id);
        this.removeById(id);
    }

    private SportItem validate(Schedule schedule, Event event) {
        SportItem item = sportItemService.getById(schedule.getSportItemId());
        if (item == null || !Objects.equals(item.getEventId(), event.getId())
                || !Integer.valueOf(1).equals(item.getStatus())) {
            throw new BusinessException("运动项目不属于该赛事，或项目已停用");
        }
        if (roundOf(schedule) < 1 || roundOf(schedule) > 10) {
            throw new BusinessException("比赛轮次应为 1 至 10");
        }
        LocalDate date = schedule.getMatchDate();
        if (date == null || date.isBefore(event.getStartDate()) || date.isAfter(event.getEndDate())) {
            throw new BusinessException("比赛日期必须在赛事起止日期内");
        }
        if (schedule.getStartTime() == null || schedule.getEndTime() == null
                || !schedule.getStartTime().isBefore(schedule.getEndTime())) {
            throw new BusinessException("比赛开始时间必须早于结束时间");
        }
        if (!StringUtils.hasText(schedule.getLocation())) {
            throw new BusinessException("请填写比赛场地");
        }
        schedule.setLocation(schedule.getLocation().trim());
        var conflicts = this.list(new LambdaQueryWrapper<Schedule>()
                .eq(Schedule::getMatchDate, date)
                .eq(Schedule::getLocation, schedule.getLocation())
                .in(Schedule::getStatus, 1, 2, 3)
                .ne(schedule.getId() != null, Schedule::getId, schedule.getId())
                .lt(Schedule::getStartTime, schedule.getEndTime())
                .gt(Schedule::getEndTime, schedule.getStartTime())
                .last("LIMIT 1 FOR UPDATE"));
        if (!conflicts.isEmpty()) {
            throw new BusinessException("该场地在所选时段已有赛程");
        }
        return item;
    }

    private int roundOf(Schedule schedule) {
        return Objects.requireNonNullElse(schedule.getRoundNo(), 1);
    }

    private void requireUnpublishedRound(Schedule schedule) {
        if (this.count(new LambdaQueryWrapper<Schedule>().eq(Schedule::getEventId, schedule.getEventId())
                .eq(Schedule::getSportItemId, schedule.getSportItemId())
                .apply("COALESCE(round_no,1) = {0}", roundOf(schedule)).ne(Schedule::getStatus, 4)
                .eq(Schedule::getMatchesPublished, true)) > 0) {
            throw new BusinessException("本轮对阵已发布，新增场次前请先撤回");
        }
    }

    private long matchCount(Long id) {
        Long count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM sport_match WHERE schedule_id=? AND is_deleted=0 AND status<>4", Long.class, id);
        return count == null ? 0 : count;
    }

    private void requireNoMatches(Long id) {
        if (matchCount(id) > 0) {
            throw new BusinessException("请先处理该赛程关联的对阵");
        }
    }

    private Schedule lockSchedule(Long id) {
        Schedule existing = this.getById(id);
        if (existing == null) {
            throw new BusinessException(ResultCode.SCHEDULE_NOT_FOUND);
        }
        eventAccess.lockActive(existing.getEventId());
        Schedule current = this.getOne(new LambdaQueryWrapper<Schedule>().eq(Schedule::getId, id).last("FOR UPDATE"));
        if (current == null) {
            throw new BusinessException(ResultCode.SCHEDULE_NOT_FOUND);
        }
        return current;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void startMatch(Long id) {
        Schedule schedule = lockSchedule(id);
        projectCoaches.requireAssigned(schedule.getSportItemId());
        if (!STATUS_PENDING.equals(schedule.getStatus())) {
            throw new BusinessException(ResultCode.BAD_REQUEST);
        }
        Event event = eventAccess.lock(schedule.getEventId());
        if (event.getStatus() != EventAccess.ONGOING) {
            throw new BusinessException("请先由赛事组织者在赛事管理中开始赛事");
        }
        SportItem item = sportItemService.getById(schedule.getSportItemId());
        if (item == null || !Integer.valueOf(1).equals(item.getStatus())) {
            throw new BusinessException("运动项目已停用或不存在");
        }
        if (item.needsMatch() && (!Boolean.TRUE.equals(schedule.getMatchesPublished()) || matchCount(id) == 0)) {
            throw new BusinessException("请先编排并发布本轮对阵");
        }
        schedule.setStatus(STATUS_ONGOING);
        this.updateById(schedule);
        jdbcTemplate.update("UPDATE sport_match SET status=2 WHERE schedule_id=? AND is_deleted=0 AND status=1", id);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void completeMatch(Long id) {
        Schedule schedule = lockSchedule(id);
        projectCoaches.requireAssigned(schedule.getSportItemId());
        if (!STATUS_ONGOING.equals(schedule.getStatus())) {
            throw new BusinessException(ResultCode.BAD_REQUEST);
        }
        Long unfinished = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM sport_match WHERE schedule_id=? AND is_deleted=0 AND status IN (1,2)",
                Long.class, id);
        if (unfinished != null && unfinished > 0) {
            throw new BusinessException("请先录入本场所有对阵的比分");
        }
        schedule.setStatus(STATUS_COMPLETED);
        this.updateById(schedule);
    }
}
