package com.sports.modules.event.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.sports.common.exception.BusinessException;
import com.sports.modules.event.dto.EventDTO;
import com.sports.modules.event.dto.EventQueryDTO;
import com.sports.modules.event.entity.Event;
import com.sports.modules.event.mapper.EventMapper;
import com.sports.modules.event.service.EventService;
import com.sports.modules.event.service.EventAccess;
import com.sports.modules.sportitem.entity.SportItem;
import com.sports.modules.registration.service.CollegeQuota;
import com.sports.modules.system.service.CollegeDirectory;
import com.sports.modules.sportitem.service.ProjectCoachAccess;
import com.sports.modules.sportitem.service.SportItemService;
import org.springframework.jdbc.core.JdbcTemplate;
import com.sports.modules.event.vo.EventVO;
import com.sports.security.util.SecurityUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.BeanUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static com.sports.modules.event.service.EventAccess.*;
import java.util.stream.Collectors;

/**
 * 赛事 Service 实现
 * 状态说明: 1-草稿 2-报名中 3-进行中 4-已结束
 *
 * @author sports
 */
@Service
@RequiredArgsConstructor
public class EventServiceImpl extends ServiceImpl<EventMapper, Event> implements EventService {

    private final EventAccess eventAccess;
    private final JdbcTemplate jdbcTemplate;
    private final SportItemService sportItemService;
    private final CollegeDirectory colleges;
    private final ProjectCoachAccess projectCoaches;

    /**
     * 自然时间推进赛事状态：
     * 1. 已过结束日期的报名中/进行中赛事自动归档为已结束；
     * 2. 已过报名截止、到达开赛日期，且待审报名为 0 并已发布赛程的赛事，自动推进为进行中。
     *    若仍有待审报名或尚未发布赛程，则保留在「报名已截止·待排程」阶段，等待组织者处理。
     */
    private void syncNaturalLifecycle() {
        if (jdbcTemplate == null) return;
        LocalDate today = LocalDate.now();
        jdbcTemplate.update("""
                UPDATE schedule s
                JOIN event e ON e.id = s.event_id AND e.is_deleted = 0
                SET s.status = 3
                WHERE s.is_deleted = 0 AND s.status IN (1, 2)
                  AND e.status IN (2, 3) AND e.end_date IS NOT NULL AND e.end_date < ?
                """, today);
        jdbcTemplate.update("""
                UPDATE event
                SET status = 4
                WHERE is_deleted = 0 AND status IN (2, 3)
                  AND end_date IS NOT NULL AND end_date < ?
                """, today);
        jdbcTemplate.update("""
                UPDATE event
                SET status = 3
                WHERE is_deleted = 0 AND status = 2
                  AND start_date IS NOT NULL AND start_date <= ?
                  AND (end_date IS NULL OR end_date >= ?)
                  AND reg_end_date IS NOT NULL AND reg_end_date < ?
                  AND NOT EXISTS (
                      SELECT 1 FROM registration r
                      WHERE r.event_id = event.id AND r.is_deleted = 0 AND r.status = 1
                  )
                  AND EXISTS (
                      SELECT 1 FROM schedule s
                      WHERE s.event_id = event.id AND s.is_deleted = 0 AND s.status <> 4 AND s.published = 1
                  )
                """, today, today, today);
    }

    @Override
    public IPage<EventVO> pageEvents(EventQueryDTO queryDTO) {
        syncNaturalLifecycle();
        if (queryDTO.getStartFrom() != null && queryDTO.getStartTo() != null
                && queryDTO.getStartFrom().isAfter(queryDTO.getStartTo())) {
            throw new BusinessException("开赛日期范围无效");
        }
        Page<Event> page = new Page<>(queryDTO.getCurrent(), queryDTO.getSize());
        boolean searchProjects = StringUtils.hasText(queryDTO.getItemName());
        boolean openOnly = Boolean.TRUE.equals(queryDTO.getOpenForRegistration());
        List<String> projectConditions = new ArrayList<>();
        if (searchProjects) {
            projectConditions.add("item_name LIKE {0} ESCAPE '!'");
        }
        List<Object> args = new ArrayList<>();
        if (searchProjects) args.add(projectNamePattern(queryDTO.getItemName()));
        if (!SecurityUtils.isAdmin() || openOnly) {
            projectConditions.add("status = 1");
        }
        if (openOnly) {
            projectConditions.add("(max_participants IS NULL OR max_participants <= 0 OR current_participants < max_participants)");
            if (SecurityUtils.isStudent()) {
                projectConditions.add(CollegeQuota.available("sport_item", "{" + args.size() + "}"));
                args.add(SecurityUtils.getLoginUser().getCollegeId());
            }
        }
        Object[] projectArgs = args.toArray();
        String projectFilter = String.join(" AND ", projectConditions);

        LambdaQueryWrapper<Event> wrapper = new LambdaQueryWrapper<>();
        wrapper.like(StringUtils.hasText(queryDTO.getName()), Event::getName, queryDTO.getName())
                .eq(StringUtils.hasText(queryDTO.getType()), Event::getType, queryDTO.getType())
                .eq(queryDTO.getStatus() != null, Event::getStatus, queryDTO.getStatus())
                .ge(queryDTO.getStartFrom() != null, Event::getStartDate, queryDTO.getStartFrom())
                .le(queryDTO.getStartTo() != null, Event::getStartDate, queryDTO.getStartTo())
                .apply(queryDTO.getYear() != null, "YEAR(start_date) = {0}", queryDTO.getYear())
                .orderByDesc(Event::getCreateTime);

        if (StringUtils.hasText(queryDTO.getStage())) {
            LocalDate today = LocalDate.now();
            String stage = queryDTO.getStage().trim().toUpperCase();
            if ("REGISTERING".equals(stage)) {
                wrapper.eq(Event::getStatus, REGISTRATION)
                        .and(w -> w.isNull(Event::getRegEndDate).or().ge(Event::getRegEndDate, today));
            } else if ("PENDING_SCHEDULE".equals(stage)) {
                wrapper.eq(Event::getStatus, REGISTRATION)
                        .isNotNull(Event::getRegEndDate)
                        .lt(Event::getRegEndDate, today);
            }
        }

        wrapper.orderByDesc(Event::getId);
        eventAccess.restrict(wrapper);
        if (Boolean.TRUE.equals(queryDTO.getOnlyMine()) && SecurityUtils.isTeacher()) {
            Long userId = SecurityUtils.getUserId();
            Long collegeId = SecurityUtils.getLoginUser().getCollegeId();
            boolean collegeResponsible = colleges.isResponsibleTeacher(userId, collegeId, false);
            List<Long> assignedEventIds = projectCoaches.assignedEventIds();
            if (collegeResponsible && !assignedEventIds.isEmpty()) {
                wrapper.and(w -> w.eq(Event::getParticipationScope, COLLEGE)
                        .or().in(Event::getId, assignedEventIds));
            } else if (collegeResponsible) {
                wrapper.eq(Event::getParticipationScope, COLLEGE);
            } else if (!assignedEventIds.isEmpty()) {
                wrapper.in(Event::getId, assignedEventIds);
            } else {
                wrapper.eq(Event::getId, -1L);
            }
        }
        if (searchProjects || openOnly) {
            wrapper.apply("EXISTS (SELECT 1 FROM sport_item WHERE event_id = event.id AND is_deleted = 0 AND "
                    + projectFilter + ")", projectArgs);
        }
        if (openOnly) {
            LocalDate today = LocalDate.now();
            wrapper.eq(Event::getStatus, REGISTRATION)
                    .le(Event::getRegStartDate, today).ge(Event::getRegEndDate, today);
            if (SecurityUtils.isStudent()) {
                wrapper.apply(eventAccess.collegeEnrollmentFilter("event", "{0}"), SecurityUtils.getLoginUser().getCollegeId());
            }
        }

        IPage<EventVO> result = this.page(page, wrapper).convert(this::convertToVO);
        if (!result.getRecords().isEmpty()) {
            List<Long> eventIds = result.getRecords().stream().map(EventVO::getId).toList();
            LambdaQueryWrapper<SportItem> countQuery = new LambdaQueryWrapper<SportItem>()
                    .select(SportItem::getEventId)
                    .in(SportItem::getEventId, eventIds);
            if (!SecurityUtils.isAdmin()) {
                countQuery.eq(SportItem::getStatus, 1);
            }
            Map<Long, Integer> projectCounts = sportItemService.list(countQuery)
                    .stream().collect(Collectors.groupingBy(SportItem::getEventId, Collectors.summingInt(item -> 1)));
            result.getRecords().forEach(event -> event.setSportItemCount(projectCounts.getOrDefault(event.getId(), 0)));
        }
        if (searchProjects && !result.getRecords().isEmpty()) {
            List<Long> eventIds = result.getRecords().stream().map(EventVO::getId).toList();
            Map<Long, List<EventVO.ProjectMatch>> matches = sportItemService.list(new LambdaQueryWrapper<SportItem>()
                            .select(SportItem::getId, SportItem::getEventId, SportItem::getName)
                            .in(SportItem::getEventId, eventIds)
                            .apply(projectFilter, projectArgs)
                            .orderByAsc(SportItem::getName, SportItem::getId))
                    .stream().collect(Collectors.groupingBy(SportItem::getEventId,
                            Collectors.mapping(item -> new EventVO.ProjectMatch(item.getId(), item.getName()),
                                    Collectors.toList())));
            result.getRecords().forEach(event -> event.setMatchingProjects(matches.getOrDefault(event.getId(), List.of())));
        }
        return result;
    }

    @Override
    public List<EventVO.PopularProject> getPopularProjects() {
        syncNaturalLifecycle();
        LocalDate today = LocalDate.now();
        Long collegeId = SecurityUtils.getLoginUser().getCollegeId();
        String query = """
                SELECT e.id AS event_id, e.event_name, e.reg_end_date, p.id AS project_id,
                       p.item_name, p.participation_mode, COALESCE(p.current_participants, 0) AS entries
                FROM event e JOIN sport_item p ON p.event_id = e.id
                WHERE e.is_deleted = 0 AND p.is_deleted = 0 AND e.status = ? AND p.status = 1
                  AND e.reg_start_date <= ? AND e.reg_end_date >= ?
                  AND (p.max_participants IS NULL OR p.max_participants <= 0
                       OR COALESCE(p.current_participants, 0) < p.max_participants)
                  AND %s
                  AND %s
                ORDER BY entries DESC, e.reg_end_date ASC, p.id ASC
                LIMIT 3
                """.formatted(eventAccess.collegeEnrollmentFilter("e", "?"), CollegeQuota.available("p", "?"));
        return jdbcTemplate.query(query, (row, index) -> new EventVO.PopularProject(row.getLong("event_id"), row.getString("event_name"),
                row.getLong("project_id"), row.getString("item_name"), row.getObject("reg_end_date", LocalDate.class),
                row.getString("participation_mode"), row.getInt("entries")), REGISTRATION, today, today,
                collegeId, collegeId);
    }

    private String projectNamePattern(String name) {
        return "%" + name.trim().replace("!", "!!").replace("%", "!%").replace("_", "!_") + "%";
    }

    @Override
    public EventVO getEventDetail(Long id) {
        syncNaturalLifecycle();
        Event event = this.getById(id);
        eventAccess.requireVisible(event);
        EventVO detail = convertToVO(event);
        if (SecurityUtils.isStudent() && COLLEGE.equals(event.getParticipationScope())) {
            detail.setCollegeRegistrationEligible(colleges.hasActiveResponsibleTeacher(SecurityUtils.getLoginUser().getCollegeId()));
        }
        if (SecurityUtils.isAdmin() && jdbcTemplate != null) {
            detail.setPreparation(buildPreparationSummary(event));
        }
        return detail;
    }

    private EventVO.PreparationSummary buildPreparationSummary(Event event) {
        Long eventId = event.getId();
        LocalDate today = LocalDate.now();
        boolean regClosed = event.getRegEndDate() != null && today.isAfter(event.getRegEndDate());

        Integer activeItems = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM sport_item WHERE event_id=? AND status=1 AND is_deleted=0",
                Integer.class, eventId);
        Long pendingRegs = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM registration WHERE event_id=? AND status=1 AND is_deleted=0",
                Long.class, eventId);
        Long approvedRegs = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM registration WHERE event_id=? AND status=2 AND is_deleted=0",
                Long.class, eventId);
        Integer scheduledItems = jdbcTemplate.queryForObject(
                """
                SELECT COUNT(DISTINCT s.sport_item_id)
                FROM schedule s
                JOIN sport_item p ON p.id = s.sport_item_id AND p.is_deleted = 0 AND p.status = 1
                WHERE s.event_id=? AND s.is_deleted=0 AND s.status<>4
                """,
                Integer.class, eventId);
        Integer totalSchedules = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM schedule WHERE event_id=? AND is_deleted=0 AND status<>4",
                Integer.class, eventId);
        Integer publishedSchedules = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM schedule WHERE event_id=? AND is_deleted=0 AND status<>4 AND published=1",
                Integer.class, eventId);
        Integer matchRequiredItems = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM sport_item p WHERE p.event_id=? AND p.status=1 AND p.is_deleted=0 AND "
                        + SportItem.MATCH_REQUIRED_SQL,
                Integer.class, eventId);
        Integer unpairedMatchSlots = jdbcTemplate.queryForObject(
                """
                SELECT COUNT(*)
                FROM schedule s
                JOIN sport_item p ON p.id = s.sport_item_id AND p.is_deleted = 0 AND p.status = 1
                WHERE s.event_id=? AND s.is_deleted=0 AND s.status<>4 AND
                """ + " " + SportItem.MATCH_REQUIRED_SQL + """
                  AND NOT EXISTS (
                      SELECT 1 FROM sport_match m
                      WHERE m.schedule_id = s.id AND m.is_deleted = 0 AND m.status <> 4
                  )
                """,
                Integer.class, eventId);

        int active = activeItems == null ? 0 : activeItems;
        long pending = pendingRegs == null ? 0L : pendingRegs;
        long approved = approvedRegs == null ? 0L : approvedRegs;
        int scheduled = scheduledItems == null ? 0 : scheduledItems;
        int totalSched = totalSchedules == null ? 0 : totalSchedules;
        int publishedSched = publishedSchedules == null ? 0 : publishedSchedules;
        int matchItems = matchRequiredItems == null ? 0 : matchRequiredItems;
        int unpaired = unpairedMatchSlots == null ? 0 : unpairedMatchSlots;
        boolean readyToStart = regClosed && pending == 0 && totalSched > 0 && publishedSched == totalSched && unpaired == 0;

        return new EventVO.PreparationSummary(
                regClosed, active, pending, approved, scheduled, totalSched, publishedSched, matchItems, unpaired, readyToStart
        );
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long createEvent(EventDTO eventDTO) {
        // 验证日期
        validateEventDates(eventDTO);

        Event event = new Event();
        BeanUtils.copyProperties(eventDTO, event);
        if (event.getParticipationScope() == null) event.setParticipationScope(OPEN);

        event.setStatus(DRAFT);
        if (event.getOrganizer() != null) {
            event.setOrganizer(event.getOrganizer().trim());
        }

        // 设置创建人
        event.setCreatorId(SecurityUtils.getUserId());

        this.save(event);
        return event.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateEvent(Long id, EventDTO eventDTO) {
        Event event = eventAccess.lock(id);

        String scope = eventDTO.getParticipationScope();
        if (scope != null && !scope.equals(event.getParticipationScope())) {
            if (event.getStatus() != DRAFT) throw new BusinessException("发布后不能更改参赛范围");
            if (OPEN.equals(scope) && sportItemService.count(new LambdaQueryWrapper<SportItem>()
                    .eq(SportItem::getEventId, id).gt(SportItem::getMaxPerCollege, 0)) > 0) {
                throw new BusinessException("请先清除项目的每学院报名上限");
            }
            event.setParticipationScope(scope);
        }

        if (event.getStatus() != DRAFT && event.getStatus() != REGISTRATION) {
            throw new BusinessException("只能编辑草稿和报名中的赛事");
        }

        // 验证日期
        validateEventDates(eventDTO);

        validateEventDates(eventDTO);
        Long outsideDates = jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM schedule WHERE event_id=? AND is_deleted=0
                AND (match_date < ? OR match_date > ?)
                """, Long.class, id, eventDTO.getStartDate(), eventDTO.getEndDate());
        if (outsideDates != null && outsideDates > 0) {
            throw new BusinessException("新日期范围需包含已有赛程");
        }
        BeanUtils.copyProperties(eventDTO, event, "status", "creatorId", "participationScope");
        if (event.getOrganizer() != null) {
            event.setOrganizer(event.getOrganizer().trim());
        }
        this.updateById(event);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteEvent(Long id) {
        Event event = eventAccess.lock(id);

        if (event.getStatus() == CANCELLED) {
            this.removeById(id);
            return;
        }
        // 只能删除草稿或已取消状态的赛事 (1-草稿 5-已取消)
        if (event.getStatus() != DRAFT) {
            throw new BusinessException("只能删除草稿或已取消状态的赛事");
        }
        // 草稿删除时同步软删除其关联数据，不再要求先逐个清空项目/公告
        jdbcTemplate.update("UPDATE sport_item SET is_deleted=1 WHERE event_id=?", id);
        jdbcTemplate.update("UPDATE event_college_coach SET is_deleted=1 WHERE event_id=?", id);
        jdbcTemplate.update("UPDATE news SET is_deleted=1 WHERE event_id=?", id);
        jdbcTemplate.update("UPDATE registration SET is_deleted=1 WHERE event_id=?", id);
        jdbcTemplate.update("UPDATE result SET is_deleted=1 WHERE event_id=?", id);
        jdbcTemplate.update("UPDATE schedule SET is_deleted=1 WHERE event_id=?", id);
        jdbcTemplate.update("UPDATE sport_match SET is_deleted=1 WHERE event_id=?", id);
        this.removeById(id);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void publishEvent(Long id) {
        Event event = eventAccess.lock(id);
        if (COLLEGE.equals(event.getParticipationScope()) && !colleges.hasActiveResponsibleTeacher()) {
            throw new BusinessException("请在用户管理为至少一个学院设置已启用的负责人后再发布");
        }

        // 只有草稿状态的赛事才能发布 (1-草稿)
        if (event.getStatus() != DRAFT) {
            throw new BusinessException("只有草稿状态的赛事才能发布");
        }

        if (event.getRegEndDate().isBefore(LocalDate.now())) {
            throw new BusinessException("报名截止日期已过，请先调整赛事日期");
        }

        // 发布后状态变为报名中 (2-报名中)
        event.setStatus(REGISTRATION);
        this.updateById(event);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void cancelEvent(Long id) {
        Event event = eventAccess.lock(id);

        if (event.getStatus() != REGISTRATION && event.getStatus() != ONGOING) {
            throw new BusinessException("只能取消报名中或进行中的赛事");
        }

        event.setStatus(CANCELLED);
        this.updateById(event);
        jdbcTemplate.update("UPDATE schedule SET status=4 WHERE event_id=? AND is_deleted=0 AND status IN (1,2)", id);
        jdbcTemplate.update("UPDATE sport_match SET status=4 WHERE event_id=? AND is_deleted=0 AND status IN (1,2)", id);
        jdbcTemplate.update("""
                UPDATE registration SET status=4, reject_reason='赛事已取消'
                WHERE event_id=? AND is_deleted=0 AND status IN (1,2)
                """, id);
        jdbcTemplate.update("UPDATE sport_item SET current_participants=0 WHERE event_id=? AND is_deleted=0", id);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void startEvent(Long id) {
        Event event = eventAccess.lock(id);
        LocalDate today = LocalDate.now();
        if (event.getStatus() != REGISTRATION || !today.isAfter(event.getRegEndDate())) {
            throw new BusinessException("只能在报名结束后开始已发布的赛事");
        }
        Long pending = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM registration WHERE event_id=? AND status=1 AND is_deleted=0", Long.class, id);
        if (pending != null && pending > 0) {
            throw new BusinessException("请先处理待审核报名");
        }
        event.setStatus(ONGOING);
        this.updateById(event);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void closeRegistration(Long id) {
        Event event = eventAccess.lock(id);
        if (event.getStatus() != REGISTRATION) {
            throw new BusinessException("只能对报名阶段的赛事执行截止报名操作");
        }
        LocalDate today = LocalDate.now();
        if (event.getRegEndDate() != null && today.isAfter(event.getRegEndDate())) {
            throw new BusinessException("该赛事报名已截止");
        }
        LocalDate yesterday = today.minusDays(1);
        event.setRegEndDate(yesterday);
        if (event.getRegStartDate() != null && event.getRegStartDate().isAfter(yesterday)) {
            event.setRegStartDate(yesterday);
        }
        this.updateById(event);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long cloneEvent(Long id) {
        Event source = eventAccess.lock(id);
        LocalDate today = LocalDate.now();
        Event copy = new Event();
        String suffix = source.getStatus() != null && source.getStatus() == CANCELLED ? "（重办）" : "（副本）";
        String baseName = source.getName() == null ? "新赛事" : source.getName().trim();
        int maxBaseLen = Math.max(1, 100 - suffix.length());
        copy.setName((baseName.length() > maxBaseLen ? baseName.substring(0, maxBaseLen) : baseName) + suffix);
        copy.setDescription(source.getDescription());
        copy.setType(source.getType());
        copy.setParticipationScope(source.getParticipationScope() == null ? OPEN : source.getParticipationScope());
        copy.setRegStartDate(today);
        copy.setRegEndDate(today.plusDays(7));
        copy.setStartDate(today.plusDays(10));
        copy.setEndDate(today.plusDays(12));
        copy.setLocation(source.getLocation());
        copy.setOrganizer(source.getOrganizer());
        copy.setContactPhone(source.getContactPhone());
        copy.setCoverImage(source.getCoverImage());
        copy.setStatus(DRAFT);
        copy.setCreatorId(SecurityUtils.getUserId());
        this.save(copy);

        List<SportItem> sourceItems = sportItemService.list(new LambdaQueryWrapper<SportItem>()
                .eq(SportItem::getEventId, id)
                .eq(SportItem::getStatus, 1)
                .orderByAsc(SportItem::getId));
        for (SportItem item : sourceItems) {
            SportItem clonedItem = new SportItem();
            clonedItem.setEventId(copy.getId());
            clonedItem.setName(item.getName());
            clonedItem.setType(item.getType());
            clonedItem.setParticipationMode(item.getParticipationMode());
            clonedItem.setMinTeamSize(item.getMinTeamSize());
            clonedItem.setMaxTeamSize(item.getMaxTeamSize());
            clonedItem.setGenderLimit(item.getGenderLimit());
            clonedItem.setScoreType(item.getScoreType());
            clonedItem.setScoreUnit(item.getScoreUnit());
            clonedItem.setSortRule(item.getSortRule());
            clonedItem.setCompetitionFormat(item.getCompetitionFormat());
            clonedItem.setRequiresMatch(item.getRequiresMatch());
            clonedItem.setMaxParticipants(item.getMaxParticipants());
            clonedItem.setMaxPerCollege(item.getMaxPerCollege());
            clonedItem.setCurrentParticipants(0);
            clonedItem.setRules(item.getRules());
            clonedItem.setStatus(1);
            clonedItem.setResponsibleCoachId(item.getResponsibleCoachId());
            sportItemService.save(clonedItem);
        }
        return copy.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void finishEvent(Long id) {
        Event event = eventAccess.lock(id);
        if (event.getStatus() != ONGOING) {
            throw new BusinessException("只能结束进行中的赛事");
        }
        jdbcTemplate.update("UPDATE schedule SET status=3 WHERE event_id=? AND status IN (1,2) AND is_deleted=0", id);
        event.setStatus(ENDED);
        this.updateById(event);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void batchChangeStatus(List<Long> ids, String action) {
        if (ids == null || ids.isEmpty() || ids.size() > 100 || ids.stream().anyMatch(id -> id == null || id <= 0)) {
            throw new BusinessException("每次请选择1至100条有效赛事");
        }
        if ("publish".equals(action)) {
            ids.stream().distinct().sorted().forEach(this::publishEvent);
        } else if ("cancel".equals(action)) {
            ids.stream().distinct().sorted().forEach(this::cancelEvent);
        } else {
            throw new BusinessException("无效的赛事批量操作");
        }
    }

    @Override
    public List<EventVO> getAvailableEvents() {
        LocalDate today = LocalDate.now();

        LambdaQueryWrapper<Event> wrapper = new LambdaQueryWrapper<>();
        // 报名中的赛事 (2-报名中)
        wrapper.eq(Event::getStatus, REGISTRATION)
                .le(Event::getRegStartDate, today)
                .ge(Event::getRegEndDate, today)
                .orderByAsc(Event::getRegEndDate);

        eventAccess.restrict(wrapper);
        return this.list(wrapper).stream()
                .map(this::convertToVO)
                .collect(Collectors.toList());
    }

    @Override
    public List<EventVO> getOngoingEvents() {
        LambdaQueryWrapper<Event> wrapper = new LambdaQueryWrapper<>();
        // 进行中的赛事 (3-进行中)
        wrapper.eq(Event::getStatus, ONGOING)
                .orderByAsc(Event::getStartDate);
        eventAccess.restrict(wrapper);

        return this.list(wrapper).stream()
                .map(this::convertToVO)
                .collect(Collectors.toList());
    }

    /**
     * 验证赛事日期
     */
    private void validateEventDates(EventDTO eventDTO) {
        if (eventDTO.getStartDate().isAfter(eventDTO.getEndDate())) {
            throw new BusinessException("开始日期不能晚于结束日期");
        }
        if (eventDTO.getRegStartDate().isAfter(eventDTO.getRegEndDate())) {
            throw new BusinessException("报名开始日期不能晚于报名截止日期");
        }
        if (eventDTO.getRegEndDate().isAfter(eventDTO.getStartDate())) {
            throw new BusinessException("报名截止日期不能晚于赛事开始日期");
        }
    }

    /**
     * 转换为 VO
     */
    private EventVO convertToVO(Event event) {
        EventVO vo = new EventVO();
        BeanUtils.copyProperties(event, vo);

        // 设置类型名称
        vo.setTypeName(getTypeName(event.getType()));

        // 设置状态名称
        vo.setStatusName(getStatusName(event.getStatus()));

        return vo;
    }

    private String getTypeName(String type) {
        if (type == null) return "";
        return switch (type) {
            case "TRACK_FIELD" -> "田径";
            case "BALL" -> "球类";
            case "SWIMMING" -> "游泳";
            case "OTHER" -> "其他";
            default -> type;
        };
    }

    private String getStatusName(Integer status) {
        if (status == null) return "";
        return switch (status) {
            case 1 -> "草稿";
            case 2 -> "报名中";
            case 3 -> "进行中";
            case 4 -> "已结束";
            case 5 -> "已取消";
            default -> String.valueOf(status);
        };
    }
}
