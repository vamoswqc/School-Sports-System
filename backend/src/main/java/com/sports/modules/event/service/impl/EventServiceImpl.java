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

    @Override
    public IPage<EventVO> pageEvents(EventQueryDTO queryDTO) {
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
        if (SecurityUtils.isStudent() || openOnly) {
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

        wrapper.orderByDesc(Event::getId);
        eventAccess.restrict(wrapper);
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
        if (SecurityUtils.isStudent() && !result.getRecords().isEmpty()) {
            List<Long> eventIds = result.getRecords().stream().map(EventVO::getId).toList();
            Map<Long, Integer> projectCounts = sportItemService.list(new LambdaQueryWrapper<SportItem>()
                            .select(SportItem::getEventId)
                            .in(SportItem::getEventId, eventIds)
                            .eq(SportItem::getStatus, 1))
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
        Event event = this.getById(id);
        eventAccess.requireVisible(event);
        EventVO detail = convertToVO(event);
        if (SecurityUtils.isStudent() && COLLEGE.equals(event.getParticipationScope())) {
            detail.setCollegeRegistrationEligible(colleges.hasActiveResponsibleTeacher(SecurityUtils.getLoginUser().getCollegeId()));
        }
        return detail;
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

        // 只能删除草稿状态的赛事 (1-草稿)
        if (event.getStatus() != DRAFT) {
            throw new BusinessException("只能删除草稿状态的赛事");
        }

        Integer items = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM sport_item WHERE event_id=? AND is_deleted=0", Integer.class, id);
        if (items != null && items > 0) {
            throw new BusinessException("请先处理赛事关联的运动项目");
        }
        Long announcements = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM news WHERE event_id=? AND is_deleted=0", Long.class, id);
        if (announcements != null && announcements > 0) {
            throw new BusinessException("请先处理赛事关联的新闻公告");
        }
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
    public void finishEvent(Long id) {
        Event event = eventAccess.lock(id);
        if (event.getStatus() != ONGOING) {
            throw new BusinessException("只能结束进行中的赛事");
        }
        Long pending = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM schedule WHERE event_id=? AND status IN (1,2) AND is_deleted=0", Long.class, id);
        if (pending != null && pending > 0) {
            throw new BusinessException("请先完成该赛事的未结束赛程");
        }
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
