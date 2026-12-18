package com.sports.modules.statistics.controller;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.sports.common.result.Result;
import com.sports.modules.event.entity.Event;
import com.sports.modules.event.dto.EventQueryDTO;
import com.sports.modules.event.service.EventAccess;
import com.sports.modules.sportitem.entity.SportItem;
import com.sports.modules.sportitem.service.SportItemService;
import com.sports.modules.system.entity.SysUser;
import com.sports.modules.system.service.SysUserService;
import com.sports.security.util.SecurityUtils;
import com.sports.common.exception.BusinessException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.util.StringUtils;
import com.sports.modules.event.service.EventService;
import com.sports.modules.registration.entity.Registration;
import com.sports.modules.registration.service.RegistrationService;
import com.sports.modules.system.service.CollegeDirectory;
import com.sports.modules.result.entity.CompetitionResult;
import com.sports.modules.result.service.CompetitionResultService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.stream.Collectors;

/**
 * 统计 Controller
 * 状态说明:
 * - Event.status: 1-草稿 2-报名中 3-进行中 4-已结束
 * - Registration.status: 1-待审核 2-已通过 3-已拒绝 4-已取消
 *
 * @author sports
 */
@Tag(name = "统计分析", description = "数据统计与图表")
@RestController
@RequestMapping("/api/statistics")
@RequiredArgsConstructor
public class StatisticsController {

    private final EventService eventService;
    private final com.sports.modules.registration.service.RegistrationRoster roster;
    private final EventAccess eventAccess;
    private final CollegeDirectory colleges;
    private final SportItemService sportItemService;
    private final SysUserService sysUserService;
    private final RegistrationService registrationService;
    private final CompetitionResultService competitionResultService;
    private final com.sports.modules.sportitem.service.ProjectCoachAccess projectCoaches;

    @Operation(summary = "获取概览统计数据")
    @GetMapping("/overview")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'EVENT_ADMIN', 'TEACHER', 'STUDENT')")
    public Result<Map<String, Object>> getOverview(EventQueryDTO range) {
        Map<String, Object> data = new HashMap<>();

        List<Long> eventIds = eventService.list(eventQuery(range)).stream().map(Event::getId).toList();
        data.put("totalEvents", eventIds.size());
        var registrations = registrationService.list(withEvents(new LambdaQueryWrapper<Registration>(), Registration::getEventId, eventIds));
        data.put("totalParticipants", registrations.stream().filter(r -> r.getStatus() == 2)
                .flatMap(row -> roster.participantIds(row).stream()).distinct().count());
        data.put("totalRegistrations", registrations.size());
        var scoreQuery = withEvents(new LambdaQueryWrapper<CompetitionResult>(), CompetitionResult::getEventId, eventIds);

        data.put("totalResults", competitionResultService.count(scoreQuery));

        return Result.success(data);
    }

    @Operation(summary = "获取赛事报名人数Top10")
    @GetMapping("/registration-top")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'EVENT_ADMIN', 'TEACHER', 'STUDENT')")
    public Result<List<Map<String, Object>>> getRegistrationTop(EventQueryDTO range) {
        // 获取所有赛事
        List<Event> events = eventService.list(eventQuery(range));

        List<Map<String, Object>> result = new ArrayList<>();
        for (Event event : events) {
            LambdaQueryWrapper<Registration> wrapper = new LambdaQueryWrapper<>();
            wrapper.eq(Registration::getEventId, event.getId())
                    .ne(Registration::getStatus, 4);  // 4-已取消
            long count = registrationService.count(wrapper);

            Map<String, Object> item = new HashMap<>();
            item.put("eventId", event.getId());
            item.put("eventName", event.getName());
            item.put("count", count);
            result.add(item);
        }

        // 按报名人数排序，取前10
        result.sort((a, b) -> Long.compare((Long) b.get("count"), (Long) a.get("count")));
        if (result.size() > 10) {
            result = result.subList(0, 10);
        }

        return Result.success(result);
    }

    @Operation(summary = "获取成绩分布统计")
    @GetMapping("/score-distribution")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'EVENT_ADMIN', 'TEACHER', 'STUDENT')")
    public Result<List<Map<String, Object>>> getScoreDistribution(@RequestParam Long eventId) {
        eventAccess.requireVisible(eventId);
        // 获取该赛事的所有成绩
        LambdaQueryWrapper<CompetitionResult> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(CompetitionResult::getEventId, eventId)
                .isNotNull(CompetitionResult::getRanking)
                .orderByAsc(CompetitionResult::getRanking);

        List<CompetitionResult> results = competitionResultService.list(wrapper);

        // 按名次范围分组统计
        Map<String, Long> rankDistribution = new LinkedHashMap<>();
        rankDistribution.put("第1-3名", results.stream().filter(r -> r.getRanking() != null && r.getRanking() >= 1 && r.getRanking() <= 3).count());
        rankDistribution.put("第4-8名", results.stream().filter(r -> r.getRanking() != null && r.getRanking() >= 4 && r.getRanking() <= 8).count());
        rankDistribution.put("第9名以后", results.stream().filter(r -> r.getRanking() != null && r.getRanking() > 8).count());

        List<Map<String, Object>> data = new ArrayList<>();
        for (Map.Entry<String, Long> entry : rankDistribution.entrySet()) {
            if (entry.getValue() > 0) {
                Map<String, Object> item = new HashMap<>();
                item.put("rankRange", entry.getKey());
                item.put("count", entry.getValue());
                data.add(item);
            }
        }

        return Result.success(data);
    }

    @Operation(summary = "获取月度趋势统计")
    @GetMapping("/monthly-trend")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'EVENT_ADMIN', 'TEACHER', 'STUDENT')")
    public Result<List<Map<String, Object>>> getMonthlyTrend(EventQueryDTO range) {
        List<Map<String, Object>> result = new ArrayList<>();
        DateTimeFormatter formatter = DateTimeFormatter.ofPattern("yyyy-MM");

        // 获取最近6个月
        validateRange(range);
        LocalDate now = range.getStartTo() == null ? LocalDate.now() : range.getStartTo();
        LocalDate firstMonth = range.getStartFrom() == null ? now.minusMonths(5).withDayOfMonth(1)
                : range.getStartFrom().withDayOfMonth(1);
        List<Long> eventIds = eventService.list(eventQuery(range)).stream().map(Event::getId).toList();
        for (LocalDate monthStart = firstMonth; !monthStart.isAfter(now); monthStart = monthStart.plusMonths(1)) {
            LocalDate monthEnd = monthStart.plusMonths(1).minusDays(1);
            String monthStr = monthStart.format(formatter);

            // 该月赛事数
            LambdaQueryWrapper<Event> eventWrapper = eventQuery(range);
            eventWrapper.ge(Event::getStartDate, monthStart)
                    .le(Event::getStartDate, monthEnd);
            long eventCount = eventService.count(eventWrapper);

            LocalDate from = range.getStartFrom() != null && range.getStartFrom().isAfter(monthStart)
                    ? range.getStartFrom() : monthStart;
            LocalDate to = now.isBefore(monthEnd) ? now : monthEnd;
            var regWrapper = withEvents(new LambdaQueryWrapper<Registration>(), Registration::getEventId, eventIds)
                    .ge(Registration::getCreateTime, from.atStartOfDay())
                    .lt(Registration::getCreateTime, to.plusDays(1).atStartOfDay());
            var registrations = registrationService.list(regWrapper);
            long registrationCount = registrations.size();
            long participantCount = registrations.stream().filter(reg -> reg.getStatus() == 2)
                    .flatMap(row -> roster.participantIds(row).stream()).distinct().count();

            Map<String, Object> item = new HashMap<>();
            item.put("month", monthStr);
            item.put("eventCount", eventCount);
            item.put("registrationCount", registrationCount);
            item.put("participantCount", participantCount);
            result.add(item);
        }

        return Result.success(result);
    }

    @Operation(summary = "获取赛事类型分布统计")
    @GetMapping("/type-distribution")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'EVENT_ADMIN', 'TEACHER', 'STUDENT')")
    public Result<List<Map<String, Object>>> getTypeDistribution(EventQueryDTO range) {
        List<Event> events = eventService.list(eventQuery(range));

        // 按类型分组
        Map<String, Long> typeCount = events.stream()
                .filter(e -> e.getType() != null)
                .collect(Collectors.groupingBy(Event::getType, Collectors.counting()));

        // 类型名称映射
        Map<String, String> typeNames = Map.of(
                "TRACK_FIELD", "田径运动会",
                "BALL", "球类",
                "BASKETBALL", "篮球联赛",
                "FOOTBALL", "足球联赛",
                "BADMINTON", "羽毛球比赛",
                "TABLE_TENNIS", "乒乓球比赛",
                "SWIMMING", "游泳比赛",
                "OTHER", "其他"
        );

        List<Map<String, Object>> result = new ArrayList<>();
        for (Map.Entry<String, Long> entry : typeCount.entrySet()) {
            Map<String, Object> item = new HashMap<>();
            item.put("type", entry.getKey());
            item.put("typeName", typeNames.getOrDefault(entry.getKey(), entry.getKey()));
            item.put("count", entry.getValue());
            result.add(item);
        }

        return Result.success(result);
    }

    @Operation(summary = "获取赛事状态统计")
    @GetMapping("/event-status")
    public Result<List<Map<String, Object>>> getEventStatusStats() {
        List<Event> events = eventService.list(eventQuery(new EventQueryDTO()));

        // 按 Integer status 分组
        Map<Integer, Long> statusCount = events.stream()
                .collect(Collectors.groupingBy(Event::getStatus, Collectors.counting()));

        List<Map<String, Object>> result = new ArrayList<>();
        // 状态名称映射: 1-草稿 2-报名中 3-进行中 4-已结束
        Map<Integer, String> statusNames = Map.of(
                1, "草稿",
                2, "报名中",
                3, "进行中",
                4, "已结束",
                5, "已取消"
        );

        for (Map.Entry<Integer, Long> entry : statusCount.entrySet()) {
            Map<String, Object> item = new HashMap<>();
            item.put("status", entry.getKey());
            item.put("statusName", statusNames.getOrDefault(entry.getKey(), String.valueOf(entry.getKey())));
            item.put("count", entry.getValue());
            result.add(item);
        }

        return Result.success(result);
    }

    @Operation(summary = "获取首页统计数据")
    @GetMapping("/dashboard")
    public Result<Map<String, Object>> getDashboardStats() {
        Map<String, Object> data = new HashMap<>();

        var events = new LambdaQueryWrapper<Event>();
        eventAccess.restrict(events);
        data.put("totalEvents", eventService.count(events));
        data.put("ongoingEvents", eventService.count(events.eq(Event::getStatus, EventAccess.ONGOING)));

        var registrations = new LambdaQueryWrapper<Registration>();
        if (!SecurityUtils.isStudent()) {
            eventAccess.restrict(registrations, Registration::getEventId);
        }
        if (SecurityUtils.isStudent()) {
            var mine = registrationService.getMyRegistrations();
            data.put("totalRegistrations", mine.size());
            data.put("pendingRegistrations", mine.stream().filter(row -> "PENDING".equals(row.getStatus())).count());
        } else {
            data.put("totalRegistrations", registrationService.count(registrations));
            long pendingRegistrations;
            if (SecurityUtils.isEventOrganizer()) {
                pendingRegistrations = registrationService.count(new LambdaQueryWrapper<Registration>()
                        .eq(Registration::getStatus, 1)
                        .inSql(Registration::getEventId,
                                "SELECT id FROM event WHERE participation_scope = 'OPEN' AND is_deleted = 0"));
            } else if (SecurityUtils.isTeacher()) {
                Long collegeId = SecurityUtils.getLoginUser().getCollegeId();
                if (colleges.isResponsibleTeacher(SecurityUtils.getUserId(), collegeId, false)) {
                    pendingRegistrations = registrationService.count(new LambdaQueryWrapper<Registration>()
                            .eq(Registration::getStatus, 1)
                            .eq(Registration::getCollegeId, collegeId)
                            .inSql(Registration::getEventId,
                                    "SELECT id FROM event WHERE participation_scope = 'COLLEGE' AND is_deleted = 0"));
                } else {
                    pendingRegistrations = 0L;
                }
            } else {
                pendingRegistrations = registrationService.count(registrations.eq(Registration::getStatus, 1));
            }
            data.put("pendingRegistrations", pendingRegistrations);
        }

        if (SecurityUtils.isStudent()) {
            data.put("totalResults", competitionResultService.getMyResults(SecurityUtils.getUserId()).size());
        } else {
            var results = new LambdaQueryWrapper<CompetitionResult>();
            eventAccess.restrictCompetition(results, CompetitionResult::getEventId);

            data.put("totalResults", competitionResultService.count(results));
        }

        return Result.success(data);
    }

    @GetMapping("/participation")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'EVENT_ADMIN', 'TEACHER')")
    public Result<Map<String, Map<String, Long>>> participation(EventQueryDTO range) {
        List<Long> ids = eventService.list(eventQuery(range)).stream().map(Event::getId).toList();
        var items = sportItemService.list(withEvents(new LambdaQueryWrapper<SportItem>(), SportItem::getEventId, ids));
        var registrations = registrationService.list(withEvents(new LambdaQueryWrapper<Registration>(), Registration::getEventId, ids)
                .eq(Registration::getStatus, 2));
        List<Long> userIds = registrations.stream().flatMap(row -> roster.participantIds(row).stream()).distinct().toList();
        List<SysUser> users = userIds.isEmpty() ? List.of() : sysUserService.listByIds(userIds);

        Map<String, Long> groups = items.stream().collect(Collectors.groupingBy(
                item -> StringUtils.hasText(item.getType()) ? item.getType() : "OTHER", Collectors.counting()));
        Map<String, Long> departments = users.stream().collect(Collectors.groupingBy(
                user -> StringUtils.hasText(user.getCollege()) ? user.getCollege() : "未填院系", Collectors.counting()));
        return Result.success(Map.of("items", groups, "departments", departments));
    }

    private LambdaQueryWrapper<Event> eventQuery(EventQueryDTO range) {
        validateRange(range);
        var query = new LambdaQueryWrapper<Event>().ge(range.getStartFrom() != null, Event::getStartDate, range.getStartFrom())
                .le(range.getStartTo() != null, Event::getStartDate, range.getStartTo());
        eventAccess.restrictCompetition(query);
        return query;
    }

    private void validateRange(EventQueryDTO range) {
        LocalDate from = range.getStartFrom();
        LocalDate to = range.getStartTo();
        if (from != null && to != null && (from.isAfter(to) || from.plusYears(2).isBefore(to))) {
            throw new BusinessException("起止日期顺序有误，统计范围最多两年");
        }
        if ((from == null) != (to == null)) {
            throw new BusinessException("请选择完整的统计日期范围");
        }
    }

    private <T> LambdaQueryWrapper<T> withEvents(LambdaQueryWrapper<T> query,
            com.baomidou.mybatisplus.core.toolkit.support.SFunction<T, Long> column, List<Long> ids) {
        return ids.isEmpty() ? query.eq(column, -1L) : query.in(column, ids);
    }
}
