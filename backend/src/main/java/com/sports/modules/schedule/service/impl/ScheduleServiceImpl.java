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
        wrapper.orderBy(true, !query.isLatestFirst(), Schedule::getMatchDate)
                .orderByAsc(Schedule::getStartTime, Schedule::getId);
        return this.page(page, wrapper).convert(this::convertToVO);
    }

    private ScheduleVO convertToVO(Schedule schedule) {
        ScheduleVO vo = new ScheduleVO();
        BeanUtils.copyProperties(schedule, vo);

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
        validate(schedule, event);
        this.save(schedule);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateSchedule(Long id, Schedule schedule) {
        Schedule existing = lockSchedule(id);
        if (!STATUS_PENDING.equals(existing.getStatus())
                || !Objects.equals(existing.getEventId(), schedule.getEventId())
                || !Objects.equals(existing.getSportItemId(), schedule.getSportItemId())) {
            throw new BusinessException("只能编辑未开始赛程，赛事和项目不能更换");
        }
        requireNoMatches(id);
        schedule.setId(id);
        schedule.setStatus(existing.getStatus());
        validate(schedule, eventAccess.lock(existing.getEventId()));
        this.updateById(schedule);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteSchedule(Long id) {
        if (!STATUS_PENDING.equals(lockSchedule(id).getStatus())) {
            throw new BusinessException("只能删除未开始的赛程");
        }
        requireNoMatches(id);
        this.removeById(id);
    }

    private void validate(Schedule schedule, Event event) {
        SportItem item = sportItemService.getById(schedule.getSportItemId());
        if (item == null || !Objects.equals(item.getEventId(), event.getId())
                || !Integer.valueOf(1).equals(item.getStatus())) {
            throw new BusinessException("运动项目不属于该赛事，或项目已停用");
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
    }

    private void requireNoMatches(Long id) {
        Long count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM sport_match WHERE schedule_id=? AND is_deleted=0", Long.class, id);
        if (count != null && count > 0) {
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
        if (!STATUS_PENDING.equals(schedule.getStatus())) {
            throw new BusinessException(ResultCode.BAD_REQUEST);
        }
        Event event = eventAccess.lock(schedule.getEventId());
        if (event.getStatus() != EventAccess.ONGOING) {
            throw new BusinessException("请先在赛事管理中开始赛事");
        }
        schedule.setStatus(STATUS_ONGOING);
        this.updateById(schedule);
        jdbcTemplate.update("UPDATE sport_match SET status=2 WHERE schedule_id=? AND is_deleted=0 AND status=1", id);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void completeMatch(Long id) {
        Schedule schedule = lockSchedule(id);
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
