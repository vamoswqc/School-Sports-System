package com.sports.modules.schedule.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.sports.common.exception.BusinessException;
import com.sports.common.result.ResultCode;
import com.sports.modules.event.entity.Event;
import com.sports.modules.event.service.EventAccess;
import com.sports.modules.event.service.EventService;
import com.sports.modules.match.entity.SportMatch;
import com.sports.modules.schedule.dto.ScheduleQueryDTO;
import com.sports.modules.schedule.entity.Schedule;
import com.sports.modules.schedule.mapper.ScheduleMapper;
import com.sports.modules.schedule.service.ScheduleService;
import com.sports.modules.schedule.vo.ScheduleVO;
import com.sports.modules.sportitem.entity.SportItem;
import com.sports.modules.sportitem.service.ProjectCoachAccess;
import com.sports.modules.sportitem.service.SportItemService;
import com.sports.security.util.SecurityUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.BeanUtils;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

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
    private final ProjectCoachAccess projectCoaches;

    // 状态常量: 1-未开始 2-进行中 3-已结束 4-已取消
    private static final Integer STATUS_PENDING = 1;
    private static final Integer STATUS_ONGOING = 2;
    private static final Integer STATUS_COMPLETED = 3;
    private static final Integer STATUS_CANCELLED = 4;

    @Override
    public IPage<ScheduleVO> pageSchedulesVO(ScheduleQueryDTO query) {
        if (query.getFromDate() != null && query.getToDate() != null
                && query.getFromDate().isAfter(query.getToDate())) {
            throw new BusinessException("赛程日期范围无效");
        }
        Page<Schedule> page = new Page<>(Objects.requireNonNullElse(query.getCurrent(), 1),
                Objects.requireNonNullElse(query.getSize(), 10));
        LambdaQueryWrapper<Schedule> wrapper = new LambdaQueryWrapper<>();
        List<Long> validItemIds = query.getSportItemIds() == null ? List.of() : query.getSportItemIds().stream()
                .filter(id -> id != null && id > 0)
                .distinct()
                .toList();
        wrapper.eq(query.getEventId() != null, Schedule::getEventId, query.getEventId())
                .eq(query.getSportItemId() != null && validItemIds.isEmpty(), Schedule::getSportItemId, query.getSportItemId())
                .in(!validItemIds.isEmpty(), Schedule::getSportItemId, validItemIds)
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
        if (query.isOnlyMine() && SecurityUtils.isTeacher()) {
            List<Long> owned = projectCoaches.assignedProjectIds(SecurityUtils.getUserId());
            if (owned.isEmpty()) {
                wrapper.eq(Schedule::getId, -1L);
            } else {
                wrapper.in(Schedule::getSportItemId, owned);
            }
        }
        if (SecurityUtils.isStudent()) {
            wrapper.ne(Schedule::getStatus, STATUS_CANCELLED)
                    .apply("(schedule.published=1 OR schedule.status IN (2,3))")
                    .apply("(schedule.matches_published=1 OR schedule.status IN (2,3) OR NOT EXISTS "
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
        SportItem item = sportItemService.getById(schedule.getSportItemId());
        if (SecurityUtils.isStudent()) {
            if (STATUS_CANCELLED.equals(schedule.getStatus())
                    || (!Boolean.TRUE.equals(schedule.getPublished()) && !List.of(2, 3).contains(schedule.getStatus()))) {
                throw new BusinessException(ResultCode.SCHEDULE_NOT_FOUND);
            }
            if (item != null && item.needsMatch()
                    && !Boolean.TRUE.equals(schedule.getMatchesPublished()) && !List.of(2, 3).contains(schedule.getStatus())) {
                throw new BusinessException(ResultCode.SCHEDULE_NOT_FOUND);
            }
        }
        if (item != null) schedule.setResponsibleCoachId(item.getResponsibleCoachId());
        return schedule;
    }

    private ScheduleVO convertToVO(Schedule schedule) {
        ScheduleVO vo = new ScheduleVO();
        BeanUtils.copyProperties(schedule, vo);
        vo.setPublished(Boolean.TRUE.equals(schedule.getPublished()));
        vo.setMatchesPublished(Boolean.TRUE.equals(schedule.getMatchesPublished()));

        if (schedule.getEventId() != null) {
            Event event = eventService.getById(schedule.getEventId());
            if (event != null) {
                vo.setEventName(event.getName());
            }
        }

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
        requireOrganizer();
        Event event = eventAccess.lockActive(schedule.getEventId());
        schedule.setId(null);
        schedule.setStatus(STATUS_PENDING);
        schedule.setRoundNo(roundOf(schedule));
        schedule.setPublished(false);
        schedule.setMatchesPublished(false);
        resolveReferee(schedule);
        SportItem item = validate(schedule, event);
        if (item.needsMatch()) requireUnpublishedRound(schedule);
        this.save(schedule);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateSchedule(Long id, Schedule schedule) {
        requireOrganizer();
        Schedule existing = lockSchedule(id);
        if (!STATUS_PENDING.equals(existing.getStatus())
                || !Objects.equals(existing.getEventId(), schedule.getEventId())
                || !Objects.equals(existing.getSportItemId(), schedule.getSportItemId())) {
            throw new BusinessException("只能编辑未开始赛程，赛事和项目不能更换");
        }
        if (Boolean.TRUE.equals(existing.getPublished())) {
            throw new BusinessException("已发布的赛程请先撤回发布后再调整");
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
        schedule.setPublished(Boolean.TRUE.equals(existing.getPublished()));
        schedule.setMatchesPublished(Boolean.TRUE.equals(existing.getMatchesPublished()));
        resolveReferee(schedule);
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
        requireOrganizer();
        Schedule existing = lockSchedule(id);
        if (!STATUS_PENDING.equals(existing.getStatus())) {
            throw new BusinessException("只能删除未开始的赛程");
        }
        if (Boolean.TRUE.equals(existing.getPublished())) {
            throw new BusinessException("已发布的赛程请先撤回后再删除");
        }
        requireNoMatches(id);
        jdbcTemplate.update("DELETE FROM schedule_participant WHERE schedule_id=?", id);
        this.removeById(id);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void changePublication(Long eventId, Long sportItemId, Long scheduleId, boolean published) {
        requireOrganizer();
        Event event = eventAccess.lock(eventId);
        if (!List.of(EventAccess.REGISTRATION, EventAccess.ONGOING).contains(event.getStatus())) {
            throw new BusinessException("只能操作未结束且已发布赛事的赛程");
        }
        List<Schedule> targets = this.list(new LambdaQueryWrapper<Schedule>()
                .eq(Schedule::getEventId, eventId)
                .eq(sportItemId != null, Schedule::getSportItemId, sportItemId)
                .eq(scheduleId != null, Schedule::getId, scheduleId)
                .ne(Schedule::getStatus, STATUS_CANCELLED)
                .orderByAsc(Schedule::getMatchDate, Schedule::getStartTime, Schedule::getId)
                .last("FOR UPDATE"));
        if (targets.isEmpty()) {
            throw new BusinessException("暂无可操作的赛程");
        }
        if (!published) {
            if (targets.stream().anyMatch(s -> !STATUS_PENDING.equals(s.getStatus()))) {
                throw new BusinessException("已开始或已结束的赛程不能撤回发布");
            }
            List<Long> ids = targets.stream().map(Schedule::getId).toList();
            String idPlaceholders = String.join(",", Collections.nCopies(ids.size(), "?"));
            Long scoredMatches = jdbcTemplate.queryForObject(
                    "SELECT COUNT(*) FROM sport_match WHERE is_deleted=0 AND status<>4 AND (score1 IS NOT NULL OR score2 IS NOT NULL) AND schedule_id IN ("
                            + idPlaceholders + ")",
                    Long.class, ids.toArray());
            Long scoredHeats = jdbcTemplate.queryForObject(
                    "SELECT COUNT(*) FROM schedule_participant WHERE (score IS NOT NULL OR result_status<>'NORMAL') AND schedule_id IN ("
                            + idPlaceholders + ")",
                    Long.class, ids.toArray());
            if ((scoredMatches != null && scoredMatches > 0) || (scoredHeats != null && scoredHeats > 0)) {
                throw new BusinessException("已录入成绩或比分的赛程不能撤回发布");
            }
            this.update(new LambdaUpdateWrapper<Schedule>().in(Schedule::getId, ids)
                    .set(Schedule::getPublished, false)
                    .set(Schedule::getMatchesPublished, false));
            return;
        }
        if (event.getRegEndDate() != null && !LocalDate.now().isAfter(event.getRegEndDate())) {
            throw new BusinessException("报名截止后才能发布赛程");
        }
        List<Long> itemIds = targets.stream().map(Schedule::getSportItemId).distinct().toList();
        String itemPlaceholders = String.join(",", Collections.nCopies(itemIds.size(), "?"));
        Long pending = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM registration WHERE event_id=? AND sport_item_id IN (" + itemPlaceholders
                        + ") AND status=1 AND is_deleted=0",
                Long.class, prependArg(eventId, itemIds));
        if (pending != null && pending > 0) {
            throw new BusinessException("请先处理涉及项目的全部待审核报名后再发布赛程");
        }

        Map<Long, SportItem> items = sportItemService.listByIds(itemIds).stream()
                .collect(Collectors.toMap(SportItem::getId, i -> i));
        List<Long> matchSlotIds = new ArrayList<>();
        Set<String> checkedRounds = new HashSet<>();
        for (Schedule target : targets) {
            SportItem item = items.get(target.getSportItemId());
            if (item == null || !item.needsMatch()) continue;
            matchSlotIds.add(target.getId());
            int roundNo = roundOf(target);
            String roundKey = item.getId() + ":" + roundNo;
            if (!checkedRounds.add(roundKey)) continue;
            List<Schedule> roundSlots = this.list(new LambdaQueryWrapper<Schedule>()
                    .eq(Schedule::getEventId, eventId)
                    .eq(Schedule::getSportItemId, item.getId())
                    .apply("COALESCE(round_no,1) = {0}", roundNo)
                    .ne(Schedule::getStatus, STATUS_CANCELLED));
            List<Long> roundSlotIds = roundSlots.stream().map(Schedule::getId).toList();
            List<Map<String, Object>> matches = jdbcTemplate.queryForList(
                    "SELECT schedule_id, player1_id, player2_id FROM sport_match WHERE is_deleted=0 AND status<>4 AND schedule_id IN ("
                            + String.join(",", Collections.nCopies(roundSlotIds.size(), "?")) + ")",
                    roundSlotIds.toArray());
            Set<Long> pairedSlots = matches.stream()
                    .map(row -> ((Number) row.get("schedule_id")).longValue())
                    .collect(Collectors.toSet());
            for (Schedule slot : roundSlots) {
                boolean willBePublished = targets.stream().anyMatch(t -> Objects.equals(t.getId(), slot.getId()))
                        || Boolean.TRUE.equals(slot.getPublished());
                if (willBePublished && !pairedSlots.contains(slot.getId())) {
                    throw new BusinessException("项目「" + item.getName() + "」第 " + roundNo + " 轮场次尚未编排对阵，请先完成对阵编排后再发布");
                }
            }
            Set<Long> players = new HashSet<>();
            for (Map<String, Object> m : matches) {
                Long p1 = m.get("player1_id") == null ? null : ((Number) m.get("player1_id")).longValue();
                Long p2 = m.get("player2_id") == null ? null : ((Number) m.get("player2_id")).longValue();
                if ((p1 != null && !players.add(p1)) || (p2 != null && !players.add(p2))) {
                    throw new BusinessException("项目「" + item.getName() + "」第 " + roundNo + " 轮存在重复参赛者，请修正后再发布");
                }
            }
        }
        List<Long> allIds = targets.stream().map(Schedule::getId).toList();
        this.update(new LambdaUpdateWrapper<Schedule>().in(Schedule::getId, allIds).set(Schedule::getPublished, true));
        if (!matchSlotIds.isEmpty()) {
            this.update(new LambdaUpdateWrapper<Schedule>().in(Schedule::getId, matchSlotIds).set(Schedule::getMatchesPublished, true));
        }
    }

    private Object[] prependArg(Long first, List<Long> rest) {
        Object[] args = new Object[rest.size() + 1];
        args[0] = first;
        for (int i = 0; i < rest.size(); i++) {
            args[i + 1] = rest.get(i);
        }
        return args;
    }

    private void requireOrganizer() {
        if (!SecurityUtils.isEventOrganizer()) {
            throw new BusinessException(ResultCode.FORBIDDEN.getCode(), "赛程编排与发布仅限赛事组织者操作");
        }
    }

    private void resolveReferee(Schedule schedule) {
        if (schedule.getRefereeId() != null) {
            schedule.setReferee(projectCoaches.requireSportsTeacher(schedule.getRefereeId()));
        } else if (!StringUtils.hasText(schedule.getReferee())) {
            schedule.setReferee(null);
        } else {
            schedule.setReferee(schedule.getReferee().trim());
        }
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

        var venueConflicts = this.list(new LambdaQueryWrapper<Schedule>()
                .eq(Schedule::getMatchDate, date)
                .eq(Schedule::getLocation, schedule.getLocation())
                .in(Schedule::getStatus, 1, 2, 3)
                .ne(schedule.getId() != null, Schedule::getId, schedule.getId())
                .lt(Schedule::getStartTime, schedule.getEndTime())
                .gt(Schedule::getEndTime, schedule.getStartTime())
                .last("LIMIT 1 FOR UPDATE"));
        if (!venueConflicts.isEmpty()) {
            throw new BusinessException("该场地在所选时段已有赛程");
        }

        if (schedule.getRefereeId() != null) {
            var refereeConflicts = this.list(new LambdaQueryWrapper<Schedule>()
                    .eq(Schedule::getMatchDate, date)
                    .eq(Schedule::getRefereeId, schedule.getRefereeId())
                    .in(Schedule::getStatus, 1, 2, 3)
                    .ne(schedule.getId() != null, Schedule::getId, schedule.getId())
                    .lt(Schedule::getStartTime, schedule.getEndTime())
                    .gt(Schedule::getEndTime, schedule.getStartTime())
                    .last("LIMIT 1 FOR UPDATE"));
            if (!refereeConflicts.isEmpty()) {
                throw new BusinessException("执裁裁判在该时段已有其他赛程安排");
            }
        }

        validateAthleteConflicts(schedule, event);
        return item;
    }

    private void validateAthleteConflicts(Schedule schedule, Event event) {
        Set<Long> targetAthletes = athletesForSchedule(schedule.getId(), schedule.getSportItemId());
        if (targetAthletes.isEmpty()) return;

        List<Schedule> overlapping = this.list(new LambdaQueryWrapper<Schedule>()
                .eq(Schedule::getEventId, event.getId())
                .eq(Schedule::getMatchDate, schedule.getMatchDate())
                .in(Schedule::getStatus, 1, 2)
                .ne(schedule.getId() != null, Schedule::getId, schedule.getId())
                .lt(Schedule::getStartTime, schedule.getEndTime())
                .gt(Schedule::getEndTime, schedule.getStartTime()));
        if (overlapping.isEmpty()) return;

        int currentRound = roundOf(schedule);
        Map<Long, String> itemNames = new HashMap<>();
        for (Schedule other : overlapping) {
            boolean sameRound = Objects.equals(other.getSportItemId(), schedule.getSportItemId())
                    && Objects.equals(roundOf(other), currentRound);
            boolean currentHasMatches = schedule.getId() != null && matchCount(schedule.getId()) > 0;
            boolean otherHasMatches = matchCount(other.getId()) > 0;
            if (sameRound && !(currentHasMatches && otherHasMatches)) {
                continue;
            }
            Set<Long> otherAthletes = athletesForSchedule(other.getId(), other.getSportItemId());
            List<Long> conflicts = targetAthletes.stream().filter(otherAthletes::contains).toList();
            if (!conflicts.isEmpty()) {
                String conflictItemName = itemNames.computeIfAbsent(other.getSportItemId(), id -> {
                    SportItem found = sportItemService.getById(id);
                    return found != null ? found.getName() : "其他项目";
                });
                String names = athleteNames(conflicts.stream().limit(3).toList());
                throw new BusinessException("参赛选手时间冲突：" + names + " 在该时段已有「" + conflictItemName + "」赛程");
            }
        }
    }

    private Set<Long> athletesForSchedule(Long scheduleId, Long sportItemId) {
        if (scheduleId != null) {
            List<Map<String, Object>> matches = jdbcTemplate.queryForList(
                    "SELECT player1_id, player2_id FROM sport_match WHERE schedule_id=? AND is_deleted=0 AND status<>4",
                    scheduleId);
            if (!matches.isEmpty()) {
                Set<Long> captains = new HashSet<>();
                for (Map<String, Object> m : matches) {
                    if (m.get("player1_id") != null) captains.add(((Number) m.get("player1_id")).longValue());
                    if (m.get("player2_id") != null) captains.add(((Number) m.get("player2_id")).longValue());
                }
                return expandRegistrationsToMembers(sportItemId, captains);
            }
        }
        return expandRegistrationsToMembers(sportItemId, null);
    }

    private Set<Long> expandRegistrationsToMembers(Long sportItemId, Set<Long> captains) {
        List<Long> regUserIds = jdbcTemplate.queryForList(
                "SELECT user_id FROM registration WHERE sport_item_id=? AND status=2 AND is_deleted=0",
                Long.class, sportItemId);
        List<Long> filteredCaptains = captains == null ? regUserIds
                : regUserIds.stream().filter(captains::contains).toList();
        if (filteredCaptains.isEmpty()) return Set.of();

        String placeholders = String.join(",", Collections.nCopies(filteredCaptains.size(), "?"));
        Object[] args = prependArg(sportItemId, filteredCaptains);
        List<Map<String, Object>> memberRows = jdbcTemplate.queryForList("""
                SELECT r.user_id AS captain_id, rm.user_id AS member_id
                FROM registration r
                LEFT JOIN registration_member rm ON rm.registration_id=r.id
                WHERE r.sport_item_id=? AND r.status=2 AND r.is_deleted=0 AND r.user_id IN (%s)
                """.formatted(placeholders), args);
        Set<Long> athletes = new HashSet<>();
        for (Map<String, Object> row : memberRows) {
            Object member = row.get("member_id");
            Object captain = row.get("captain_id");
            if (member != null) athletes.add(((Number) member).longValue());
            else if (captain != null) athletes.add(((Number) captain).longValue());
        }
        return athletes;
    }

    private String athleteNames(List<Long> userIds) {
        if (userIds.isEmpty()) return "";
        String placeholders = String.join(",", Collections.nCopies(userIds.size(), "?"));
        List<String> names = jdbcTemplate.queryForList(
                "SELECT COALESCE(NULLIF(real_name,''),username) FROM sys_user WHERE id IN (" + placeholders + ")",
                String.class, userIds.toArray());
        return String.join("、", names);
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
        if (!Boolean.TRUE.equals(schedule.getPublished())) {
            throw new BusinessException("请先由赛事组织者发布该赛程后再开赛");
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
            throw new BusinessException("请先由赛事组织者编排并发布本轮对阵");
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
