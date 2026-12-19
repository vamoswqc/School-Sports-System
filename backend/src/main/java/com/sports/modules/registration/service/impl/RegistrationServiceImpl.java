package com.sports.modules.registration.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.sports.common.exception.BusinessException;
import com.sports.common.result.ResultCode;
import com.sports.modules.event.entity.Event;
import com.sports.modules.event.service.EventService;
import com.sports.modules.event.service.EventAccess;
import org.springframework.util.StringUtils;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.sports.modules.registration.dto.RegistrationDTO;
import com.sports.modules.registration.entity.Registration;
import com.sports.modules.registration.mapper.RegistrationMapper;
import com.sports.modules.registration.service.RegistrationService;
import com.sports.modules.registration.vo.RegistrationVO;
import com.sports.modules.sportitem.entity.SportItem;
import com.sports.modules.sportitem.service.ProjectCoachAccess;
import com.sports.modules.sportitem.service.SportItemService;
import com.sports.modules.system.entity.SysUser;
import com.sports.modules.system.service.SysUserService;
import com.sports.modules.system.service.CollegeDirectory;
import com.sports.security.util.SecurityUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.BeanUtils;
import org.springframework.stereotype.Service;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Comparator;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 报名 Service 实现
 *
 * @author sports
 */
@Service
@RequiredArgsConstructor
public class RegistrationServiceImpl extends ServiceImpl<RegistrationMapper, Registration> implements RegistrationService {

    private final EventService eventService;
    private final com.sports.modules.registration.service.RegistrationRoster roster;
    private final EventAccess eventAccess;
    private final SportItemService sportItemService;
    private final JdbcTemplate jdbcTemplate;
    private final com.sports.modules.registration.service.CollegeQuota collegeQuota;
    private final SysUserService sysUserService;
    private final CollegeDirectory colleges;
    private final ProjectCoachAccess projectCoaches;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long register(RegistrationDTO dto) {
        Long userId = SecurityUtils.getUserId();

        Event event = eventAccess.lock(dto.getEventId());
        // 检查赛事状态 (2-报名中)
        if (event.getStatus() == null || event.getStatus() != 2) {
            throw new BusinessException(ResultCode.EVENT_NOT_PUBLISHED);
        }

        // 检查报名时间
        LocalDate today = LocalDate.now();
        if (today.isBefore(event.getRegStartDate())) {
            throw new BusinessException(ResultCode.EVENT_REGISTRATION_NOT_STARTED);
        }
        if (today.isAfter(event.getRegEndDate())) {
            throw new BusinessException(ResultCode.EVENT_REGISTRATION_ENDED);
        }

        // 检查项目
        SportItem sportItem = sportItemService.getById(dto.getSportItemId());
        if (sportItem == null || !sportItem.getEventId().equals(dto.getEventId())) {
            throw new BusinessException(ResultCode.SPORT_ITEM_NOT_FOUND);
        }

        if (!Integer.valueOf(1).equals(sportItem.getStatus())) {
            throw new BusinessException("该运动项目已停用");
        }

        Registration existing = this.getOne(new LambdaQueryWrapper<Registration>()
                .eq(Registration::getSportItemId, sportItem.getId())
                .eq(Registration::getUserId, userId).last("FOR UPDATE"));
        if (existing != null && !Integer.valueOf(4).equals(existing.getStatus())) {
            throw new BusinessException(ResultCode.REGISTRATION_ALREADY_EXISTS);
        }

        // 检查人数限制
        if (sportItem.getMaxParticipants() != null && sportItem.getMaxParticipants() > 0
                && sportItem.getCurrentParticipants() >= sportItem.getMaxParticipants()) {
            throw new BusinessException(ResultCode.REGISTRATION_LIMIT_EXCEEDED);
        }

        SysUser user = sysUserService.getById(userId);
        String college = user == null ? null : user.getCollege();
        Long collegeId = user == null ? null : user.getCollegeId();
        Long teamCollege = null;
        if (EventAccess.COLLEGE.equals(event.getParticipationScope())) {
            if (user == null || user.getCollegeId() == null) {
                throw new BusinessException("请先补全学院信息");
            }
            if (!colleges.hasActiveResponsibleTeacher(collegeId)) {
                throw new BusinessException("你的学院尚未设置已启用的负责人");
            }
            if (sportItem.getMaxPerCollege() != null && sportItem.getMaxPerCollege() > 0
                    && collegeQuota.used(sportItem.getId(), collegeId) >= sportItem.getMaxPerCollege()) {
                throw new BusinessException("该项目的本学院报名名额已满");
            }
            teamCollege = collegeId;
        }
        List<Long> members = roster.validate(sportItem, dto, user, teamCollege);

        // 创建报名记录
        Registration registration = new Registration();
        registration.setEventId(dto.getEventId());
        registration.setSportItemId(dto.getSportItemId());
        registration.setUserId(userId);
        registration.setCollege(college);
        registration.setCollegeId(collegeId);
        registration.setStatus(1);  // 1-待审核
        registration.setRemark(dto.getRemark());
        registration.setTeamName("TEAM".equals(sportItem.getParticipationMode()) ? dto.getTeamName().trim() : null);

        if (existing == null) {
            this.save(registration);
        } else {
            Long id = existing.getId();
            this.update(new LambdaUpdateWrapper<Registration>().eq(Registration::getId, id)
                    .set(Registration::getStatus, 1)
                    .set(Registration::getCollege, college)
                    .set(Registration::getCollegeId, collegeId)
                    .set(Registration::getTeamName, registration.getTeamName())
                    .set(Registration::getCreateTime, LocalDateTime.now())
                    .set(Registration::getRemark, dto.getRemark())
                    .set(Registration::getReviewerId, null)
                    .set(Registration::getReviewTime, null)
                    .set(Registration::getReviewRemark, null));
            registration.setId(id);
        }
        roster.save(registration, members);
        changeParticipants(sportItem.getId(), 1);
        return registration.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void cancelRegistration(Long id) {
        Registration registration = this.getById(id);
        if (registration == null) {
            throw new BusinessException(ResultCode.REGISTRATION_NOT_FOUND);
        }

        // 只能取消自己的报名，或由赛事组织者取消公开赛报名
        if (!registration.getUserId().equals(SecurityUtils.getUserId()) && !SecurityUtils.isEventOrganizer()) {
            throw new BusinessException(ResultCode.FORBIDDEN);
        }
        Event event = eventAccess.lockActive(registration.getEventId());
        if (SecurityUtils.isEventOrganizer() && EventAccess.COLLEGE.equals(event.getParticipationScope())) {
            throw new BusinessException("学院代表赛报名请由学生本人或所属学院负责人处理");
        }
        registration = lockRegistration(id);

        // 只能取消待审核的报名 (1-待审核)
        if (registration.getStatus() == null || registration.getStatus() != 1) {
            throw new BusinessException(ResultCode.REGISTRATION_CANNOT_CANCEL);
        }

        registration.setStatus(4);  // 4-已取消
        this.updateById(registration);

        changeParticipants(registration.getSportItemId(), -1);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void reviewRegistration(Long id, String status, String remark) {
        Registration registration = this.getById(id);
        if (registration == null) {
            throw new BusinessException(ResultCode.REGISTRATION_NOT_FOUND);
        }

        Event event = eventAccess.lockActive(registration.getEventId());
        registration = lockRegistration(id);
        boolean collegeEvent = EventAccess.COLLEGE.equals(event.getParticipationScope());
        if (SecurityUtils.isTeacher()) {
            if (collegeEvent) {
                if (!requireReviewerCollege(true).equals(registration.getCollegeId())) {
                    throw new BusinessException(ResultCode.FORBIDDEN);
                }
            } else {
                // 公开赛：该项目的现任负责人可以审核自己项目的报名。
                projectCoaches.requireAssigned(registration.getSportItemId());
            }
        } else if (SecurityUtils.isEventOrganizer()) {
            if (collegeEvent) {
                throw new BusinessException(ResultCode.FORBIDDEN.getCode(), "学院代表赛的报名由各学院负责人审核本院学生，赛事组织者可查看各院进度");
            }
        } else {
            throw new BusinessException(ResultCode.FORBIDDEN);
        }

        // 只能审核待审核的报名 (1-待审核)
        if (registration.getStatus() == null || registration.getStatus() != 1) {
            throw new BusinessException("只能审核待审核的报名");
        }

        if (status == null) {
            throw new BusinessException("请选择审核结果");
        }
        int statusCode = switch (status) {
            case "APPROVED" -> 2;
            case "REJECTED" -> 3;
            default -> throw new BusinessException("审核结果无效");
        };
        if ((statusCode == 3 && !StringUtils.hasText(remark)) || (remark != null && remark.length() > 255)) {
            throw new BusinessException("驳回时请输入原因，审核意见最多255个字符");
        }
        registration.setStatus(statusCode);
        registration.setReviewerId(SecurityUtils.getUserId());
        registration.setReviewTime(LocalDateTime.now());
        registration.setReviewRemark(remark);

        this.updateById(registration);

        // 如果拒绝(3)，减少报名人数
        if (statusCode == 3) {
            changeParticipants(registration.getSportItemId(), -1);
        }
    }

    @Override
    public IPage<RegistrationVO> pageRegistrations(Integer current, Integer size, Long eventId, Long sportItemId, String status) {
        return pageRegistrations(current, size, eventId, sportItemId, status, null, null);
    }

    @Override
    public IPage<RegistrationVO> pageRegistrations(Integer current, Integer size, Long eventId, Long sportItemId, String status, String scope) {
        return pageRegistrations(current, size, eventId, sportItemId, status, scope, null);
    }

    @Override
    public IPage<RegistrationVO> pageRegistrations(Integer current, Integer size, Long eventId, Long sportItemId, String status, String scope, String keyword) {
        return pageRegistrations(current, size, eventId, sportItemId, null, status, scope, keyword);
    }

    @Override
    public IPage<RegistrationVO> pageRegistrations(Integer current, Integer size, Long eventId, Long sportItemId, List<Long> sportItemIds, String status, String scope, String keyword) {
        Page<Registration> page = new Page<>(current, size);
        String normalizedScope = parseScope(scope);
        LambdaQueryWrapper<Registration> query = managementQuery(eventId, sportItemId, sportItemIds, status, normalizedScope, keyword);
        if (query == null) {
            return new Page<RegistrationVO>(current, size).setRecords(List.of()).setTotal(0);
        }
        boolean publicView = "PUBLIC".equals(normalizedScope);
        boolean readOnlyView = publicView;
        return convertToVOPage(this.page(page, query), publicView, readOnlyView);
    }

    @Override
    public RegistrationVO.ProjectSummary summarizeProject(Long eventId, Long sportItemId) {
        return summarizeProject(eventId, sportItemId, null);
    }

    @Override
    public RegistrationVO.ProjectSummary summarizeProject(Long eventId, Long sportItemId, String scope) {
        Event event = eventAccess.requireVisible(eventId);
        SportItem item = sportItemService.getById(sportItemId);
        if (item == null || !eventId.equals(item.getEventId())) {
            throw new BusinessException(ResultCode.SPORT_ITEM_NOT_FOUND);
        }
        String normalizedScope = parseScope(scope);
        Long collegeId = null;
        Long auditedByUserId = null;
        boolean approvedOnly = false;
        if ("PUBLIC".equals(normalizedScope)) {
            collegeId = null;
            approvedOnly = true;
        } else if (SecurityUtils.isStudent() || SecurityUtils.isSystemAdmin()) {
            throw new BusinessException(ResultCode.FORBIDDEN);
        } else if (SecurityUtils.isTeacher()) {
            if ("COLLEGE".equals(normalizedScope)) {
                TeacherRegistrationScope teacherScope = teacherRegistrationScope();
                if (teacherScope.collegeId() != null) {
                    collegeId = teacherScope.collegeId();
                } else if (teacherScope.hasHistoricalCollegeReviews()) {
                    auditedByUserId = SecurityUtils.getUserId();
                } else {
                    throw new BusinessException(ResultCode.FORBIDDEN);
                }
            } else if ("PROJECT".equals(normalizedScope)) {
                TeacherRegistrationScope teacherScope = teacherRegistrationScope();
                if (!teacherScope.managedProjectIds().contains(sportItemId)) {
                    return emptySummary(event, item);
                }
                collegeId = null;
            } else {
                TeacherRegistrationScope teacherScope = teacherRegistrationScope();
                if (teacherScope.managedProjectIds().contains(sportItemId)) {
                    collegeId = null;
                } else if (teacherScope.collegeLead() && teacherScope.collegeId() != null) {
                    collegeId = teacherScope.collegeId();
                } else if (teacherScope.hasHistoricalCollegeReviews()) {
                    auditedByUserId = SecurityUtils.getUserId();
                } else if (teacherScope.collegeId() != null) {
                    collegeId = teacherScope.collegeId();
                    approvedOnly = true;
                } else {
                    return emptySummary(event, item);
                }
            }
        }
        String statusSql = approvedOnly ? "r.status = 2" : "r.status IN (1,2)";
        List<RegistrationVO.CollegeCount> groups = jdbcTemplate.query("""
                        SELECT COALESCE(c.name, r.college, '未填学院') AS academy,
                               SUM(r.status=1) AS pending, SUM(r.status=2) AS approved
                        FROM registration r LEFT JOIN college c ON c.id=r.college_id
                        WHERE r.event_id=? AND r.sport_item_id=? AND r.is_deleted=0 AND\s""" + statusSql + "\n" + """
                          AND (? IS NULL OR r.college_id=?)
                          AND (? IS NULL OR r.audit_by=?)
                        GROUP BY academy ORDER BY academy
                        """, (row, index) -> new RegistrationVO.CollegeCount(row.getString("academy"),
                        row.getInt("pending"), row.getInt("approved")),
                eventId, sportItemId, collegeId, collegeId, auditedByUserId, auditedByUserId);
        return new RegistrationVO.ProjectSummary(event.getRegEndDate(),
                item.getMaxPerCollege() == null ? 0 : item.getMaxPerCollege(), "TEAM".equals(item.getParticipationMode()),
                groups.stream().mapToInt(RegistrationVO.CollegeCount::pending).sum(),
                groups.stream().mapToInt(RegistrationVO.CollegeCount::approved).sum(), groups);
    }

    private RegistrationVO.ProjectSummary emptySummary(Event event, SportItem item) {
        return new RegistrationVO.ProjectSummary(event.getRegEndDate(),
                item.getMaxPerCollege() == null ? 0 : item.getMaxPerCollege(), "TEAM".equals(item.getParticipationMode()),
                0, 0, List.of());
    }

    @Override
    public List<RegistrationVO> exportRegistrations(Long eventId, Long sportItemId, String status) {
        return exportRegistrations(eventId, sportItemId, status, null);
    }

    @Override
    public List<RegistrationVO> exportRegistrations(Long eventId, Long sportItemId, String status, String scope) {
        String normalizedScope = parseScope(scope);
        LambdaQueryWrapper<Registration> query = managementQuery(eventId, sportItemId, status, normalizedScope, null);
        if (query == null) {
            return List.of();
        }
        boolean publicView = "PUBLIC".equals(normalizedScope);
        boolean readOnlyView = publicView;
        return convertToVOList(this.list(query), publicView, readOnlyView);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void reviewBatch(List<Long> ids, String status, String reason) {
        if (ids == null || ids.isEmpty() || ids.size() > 100 || ids.stream().anyMatch(id -> id == null || id <= 0)) {
            throw new BusinessException("每次请选择1至100条有效报名");
        }
        List<Long> distinctIds = ids.stream().distinct().toList();
        List<Registration> registrations = this.listByIds(distinctIds);
        if (registrations.size() != distinctIds.size()) {
            throw new BusinessException("部分报名已失效，请刷新列表");
        }
        registrations.stream().sorted(Comparator.comparing(Registration::getEventId).thenComparing(Registration::getId))
                .forEach(row -> reviewRegistration(row.getId(), status, reason));
    }

    private record TeacherRegistrationScope(Long collegeId, boolean collegeLead,
                                            boolean hasHistoricalCollegeReviews, List<Long> managedProjectIds) {}

    private TeacherRegistrationScope teacherRegistrationScope() {
        Long userId = SecurityUtils.getUserId();
        Long collegeId = SecurityUtils.getLoginUser().getCollegeId();
        boolean collegeLead = colleges.isResponsibleTeacher(userId, collegeId, false);
        boolean hasHistorical = !collegeLead && colleges.hasHistoricalCollegeReviews(userId);
        List<Long> managedProjectIds = projectCoaches.managedOrHistoricalProjectIds(userId);
        return new TeacherRegistrationScope(collegeId, collegeLead, hasHistorical,
                managedProjectIds == null ? List.of() : managedProjectIds);
    }

    private String parseScope(String scope) {
        if (scope == null || scope.isBlank()) return null;
        return switch (scope.trim().toUpperCase()) {
            case "PUBLIC" -> "PUBLIC";
            case "COLLEGE" -> "COLLEGE";
            case "PROJECT" -> "PROJECT";
            default -> throw new BusinessException("报名查询范围无效");
        };
    }

    private LambdaQueryWrapper<Registration> managementQuery(Long eventId, Long sportItemId, String status, String scope, String keyword) {
        return managementQuery(eventId, sportItemId, null, status, scope, keyword);
    }

    private LambdaQueryWrapper<Registration> managementQuery(Long eventId, Long sportItemId, List<Long> sportItemIds, String status, String scope, String keyword) {
        LambdaQueryWrapper<Registration> wrapper = new LambdaQueryWrapper<>();
        Integer statusCode = parseStatus(status);
        List<Long> validItemIds = sportItemIds == null ? List.of() : sportItemIds.stream()
                .filter(id -> id != null && id > 0)
                .distinct()
                .toList();
        wrapper.eq(eventId != null, Registration::getEventId, eventId)
                .eq(sportItemId != null && validItemIds.isEmpty(), Registration::getSportItemId, sportItemId)
                .in(!validItemIds.isEmpty(), Registration::getSportItemId, validItemIds)
                .orderByDesc(Registration::getCreateTime);

        wrapper.orderByDesc(Registration::getId);
        if (StringUtils.hasText(keyword)) {
            String escaped = keyword.trim()
                    .replace("!", "!!")
                    .replace("%", "!%")
                    .replace("_", "!_");
            String pattern = "%" + escaped + "%";
            wrapper.and(q -> q
                    .apply("registration.team_name LIKE {0} ESCAPE '!'", pattern)
                    .or().apply("registration.college LIKE {0} ESCAPE '!'", pattern)
                    .or().apply("EXISTS (SELECT 1 FROM sys_user u WHERE u.id = registration.user_id AND (u.real_name LIKE {0} ESCAPE '!' OR u.student_no LIKE {0} ESCAPE '!' OR u.department LIKE {0} ESCAPE '!'))", pattern)
                    .or().apply("EXISTS (SELECT 1 FROM registration_member rm JOIN sys_user u ON u.id = rm.user_id WHERE rm.registration_id = registration.id AND (u.real_name LIKE {0} ESCAPE '!' OR u.student_no LIKE {0} ESCAPE '!'))", pattern)
                    .or().apply("EXISTS (SELECT 1 FROM sport_item si WHERE si.id = registration.sport_item_id AND si.item_name LIKE {0} ESCAPE '!')", pattern)
                    .or().apply("EXISTS (SELECT 1 FROM event ev WHERE ev.id = registration.event_id AND ev.event_name LIKE {0} ESCAPE '!')", pattern));
        }
        if ("PUBLIC".equals(scope)) {
            if (statusCode != null && statusCode != 2) {
                return null;
            }
            wrapper.eq(Registration::getStatus, 2);
        } else if (SecurityUtils.isStudent() || SecurityUtils.isSystemAdmin()) {
            throw new BusinessException(ResultCode.FORBIDDEN);
        } else if (SecurityUtils.isTeacher()) {
            if ("COLLEGE".equals(scope)) {
                // 本院报名审核对所有教师开放只读查询；是否可审核仍由 canReview 的现任负责人判断决定
                TeacherRegistrationScope teacherScope = teacherRegistrationScope();
                Long userId = SecurityUtils.getUserId();
                Long collegeId = teacherScope.collegeId();
                if (collegeId != null) {
                    wrapper.eq(statusCode != null, Registration::getStatus, statusCode)
                            .and(c -> c.eq(Registration::getCollegeId, collegeId)
                                    .or()
                                    .eq(Registration::getReviewerId, userId))
                            .inSql(Registration::getEventId,
                                    "SELECT id FROM event WHERE participation_scope = 'COLLEGE' AND is_deleted = 0");
                } else if (teacherScope.hasHistoricalCollegeReviews()) {
                    wrapper.eq(statusCode != null, Registration::getStatus, statusCode)
                            .eq(Registration::getReviewerId, userId)
                            .inSql(Registration::getEventId,
                                    "SELECT id FROM event WHERE participation_scope = 'COLLEGE' AND is_deleted = 0");
                } else {
                    throw new BusinessException(ResultCode.FORBIDDEN);
                }
            } else if ("PROJECT".equals(scope)) {
                TeacherRegistrationScope teacherScope = teacherRegistrationScope();
                if (teacherScope.managedProjectIds().isEmpty()) {
                    return null;
                }
                wrapper.eq(statusCode != null, Registration::getStatus, statusCode)
                        .in(Registration::getSportItemId, teacherScope.managedProjectIds());
            } else {
                TeacherRegistrationScope teacherScope = teacherRegistrationScope();
                boolean hasCollegeScope = teacherScope.collegeId() != null;
                boolean hasHistoricalCollege = teacherScope.hasHistoricalCollegeReviews();
                boolean hasProjectScope = !teacherScope.managedProjectIds().isEmpty();
                if (!hasCollegeScope && !hasHistoricalCollege && !hasProjectScope) {
                    return null;
                }
                Long userId = SecurityUtils.getUserId();
                wrapper.eq(statusCode != null, Registration::getStatus, statusCode);
                wrapper.and(q -> {
                    boolean added = false;
                    if (teacherScope.collegeLead() && hasCollegeScope) {
                        q.nested(c -> c.and(inner -> inner.eq(Registration::getCollegeId, teacherScope.collegeId())
                                        .or()
                                        .eq(Registration::getReviewerId, userId))
                                .inSql(Registration::getEventId,
                                        "SELECT id FROM event WHERE participation_scope = 'COLLEGE' AND is_deleted = 0"));
                        added = true;
                    } else if (hasHistoricalCollege) {
                        q.nested(c -> c.eq(Registration::getReviewerId, userId)
                                .inSql(Registration::getEventId,
                                        "SELECT id FROM event WHERE participation_scope = 'COLLEGE' AND is_deleted = 0"));
                        added = true;
                    }
                    if (hasCollegeScope) {
                        if (added) q.or();
                        q.nested(c -> c.eq(Registration::getCollegeId, teacherScope.collegeId())
                                .eq(Registration::getStatus, 2));
                        added = true;
                    }
                    if (hasProjectScope) {
                        if (added) q.or();
                        q.in(Registration::getSportItemId, teacherScope.managedProjectIds());
                    }
                });
            }
        } else {
            wrapper.eq(statusCode != null, Registration::getStatus, statusCode);
        }
        eventAccess.restrict(wrapper, Registration::getEventId);
        return wrapper;
    }

    private Long requireReviewerCollege(boolean lock) {
        Long collegeId = SecurityUtils.getLoginUser().getCollegeId();
        if (!colleges.isResponsibleTeacher(SecurityUtils.getUserId(), collegeId, lock)) {
            throw new BusinessException(ResultCode.FORBIDDEN);
        }
        return collegeId;
    }

    @Override
    public List<RegistrationVO> getMyRegistrations() {
        Long userId = SecurityUtils.getUserId();

        LambdaQueryWrapper<Registration> wrapper = new LambdaQueryWrapper<>();
        wrapper.and(query -> query.eq(Registration::getUserId, userId).or().apply(
                "EXISTS (SELECT 1 FROM registration_member rm WHERE rm.registration_id=registration.id AND rm.user_id={0})", userId))
                .orderByDesc(Registration::getCreateTime);

        List<Registration> registrations = this.list(wrapper);
        return convertToVOList(registrations);
    }

    @Override
    public boolean hasRegistered(Long eventId, Long sportItemId, Long userId) {
        LambdaQueryWrapper<Registration> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(Registration::getEventId, eventId)
                .eq(Registration::getSportItemId, sportItemId)
                .and(query -> query.eq(Registration::getUserId, userId).or().apply(
                        "EXISTS (SELECT 1 FROM registration_member rm WHERE rm.registration_id=registration.id AND rm.user_id={0})", userId))
                .ne(Registration::getStatus, 4);  // 4-已取消

        return this.count(wrapper) > 0;
    }

    /**
     * 批量转换为VO分页（优化N+1查询）
     */
    private IPage<RegistrationVO> convertToVOPage(IPage<Registration> page, boolean publicView, boolean readOnlyView) {
        List<Registration> records = page.getRecords();
        List<RegistrationVO> voList = convertToVOList(records, publicView, readOnlyView);

        Page<RegistrationVO> voPage = new Page<>(page.getCurrent(), page.getSize(), page.getTotal());
        voPage.setRecords(voList);
        return voPage;
    }

    /**
     * 批量转换为VO列表（优化N+1查询）
     */
    private List<RegistrationVO> convertToVOList(List<Registration> registrations) {
        return convertToVOList(registrations, false, false);
    }

    private List<RegistrationVO> convertToVOList(List<Registration> registrations, boolean publicView, boolean readOnlyView) {
        if (registrations.isEmpty()) {
            return List.of();
        }

        // 收集所有需要查询的ID
        Set<Long> eventIds = registrations.stream().map(Registration::getEventId).collect(Collectors.toSet());
        Set<Long> sportItemIds = registrations.stream().map(Registration::getSportItemId).collect(Collectors.toSet());
        Set<Long> userIds = registrations.stream().map(Registration::getUserId).collect(Collectors.toSet());
        if (!publicView) {
            Set<Long> reviewerIds = registrations.stream()
                    .map(Registration::getReviewerId)
                    .filter(id -> id != null)
                    .collect(Collectors.toSet());
            userIds.addAll(reviewerIds);
        }

        // 批量查询关联数据
        Map<Long, Event> eventMap = eventService.listByIds(eventIds).stream()
                .collect(Collectors.toMap(Event::getId, e -> e));
        Map<Long, SportItem> sportItemMap = sportItemService.listByIds(sportItemIds).stream()
                .collect(Collectors.toMap(SportItem::getId, s -> s));
        Map<Long, SysUser> userMap = sysUserService.listByIds(userIds).stream()
                .collect(Collectors.toMap(SysUser::getId, u -> u));

        // 转换
        return registrations.stream().map(registration -> {
            RegistrationVO vo = new RegistrationVO();
            BeanUtils.copyProperties(registration, vo);
            Event reviewEvent = eventMap.get(registration.getEventId());
            SportItem sportItem = sportItemMap.get(registration.getSportItemId());
            boolean projectLead = SecurityUtils.isTeacher()
                    && sportItem != null
                    && java.util.Objects.equals(sportItem.getResponsibleCoachId(), SecurityUtils.getUserId());
            if (readOnlyView) {
                vo.setCanReview(false);
            } else {
                boolean collegeLead = SecurityUtils.isTeacher()
                        && java.util.Objects.equals(registration.getCollegeId(), SecurityUtils.getLoginUser().getCollegeId())
                        && colleges.isResponsibleTeacher(SecurityUtils.getUserId(), registration.getCollegeId(), false);
                boolean openReviewer = SecurityUtils.isEventOrganizer() || projectLead;
                vo.setCanReview(registration.getStatus() == 1 && reviewEvent != null
                        && List.of(2, 3).contains(reviewEvent.getStatus())
                        && (EventAccess.COLLEGE.equals(reviewEvent.getParticipationScope()) ? collegeLead : openReviewer));
            }

            Event event = eventMap.get(registration.getEventId());
            if (event != null) {
                vo.setEventName(event.getName());
                vo.setEventStatus(event.getStatus());
                vo.setParticipationScope(event.getParticipationScope());
            }

            if (sportItem != null) {
                vo.setSportItemName(sportItem.getName());
            }

            SysUser user = userMap.get(registration.getUserId());
            if (user != null) {
                vo.setUsername(user.getUsername());
                vo.setRealName(user.getRealName());
                vo.setGender(Integer.valueOf(1).equals(user.getGender()) ? "M" : Integer.valueOf(2).equals(user.getGender()) ? "F" : null);
                vo.setStudentNo(user.getStudentNo());
                if (registration.getCollege() == null) vo.setCollege(user.getCollege());
                vo.setPhone(publicView ? null : user.getPhone());
            }

            if (publicView) {
                vo.setReviewerId(null);
                vo.setReviewerName(null);
                vo.setAuditTime(null);
                vo.setAuditRemark(null);
                vo.setRemark(null);
            } else {
                if (registration.getReviewerId() != null) {
                    SysUser reviewer = userMap.get(registration.getReviewerId());
                    if (reviewer != null) {
                        vo.setReviewerName(reviewer.getRealName());
                    }
                }
                vo.setAuditTime(registration.getReviewTime());
                vo.setAuditRemark(registration.getReviewRemark());
            }

            var members = roster.members(registration.getId());
            vo.setMemberNames(members.stream().map(com.sports.modules.registration.service.RegistrationRoster.Member::name).toList());
            vo.setMemberIds(members.stream().map(com.sports.modules.registration.service.RegistrationRoster.Member::id).toList());
            vo.setMemberGenders(members.stream().map(com.sports.modules.registration.service.RegistrationRoster.Member::gender).toList());
            vo.setTeamSize(members.isEmpty() ? 1 : members.size());
            vo.setParticipationMode(registration.getTeamName() == null ? "INDIVIDUAL" : "TEAM");
            vo.setStatusName(getStatusName(registration.getStatus()));
            vo.setStatus(getStatusCode(registration.getStatus()));
            return vo;
        }).collect(Collectors.toList());
    }

    private String getStatusName(Integer status) {
        if (status == null) return "";
        return switch (status) {
            case 1 -> "待审核";
            case 2 -> "已通过";
            case 3 -> "已拒绝";
            case 4 -> "已取消";
            default -> String.valueOf(status);
        };
    }

    private String getStatusCode(Integer status) {
        if (status == null) return null;
        return switch (status) {
            case 1 -> "PENDING";
            case 2 -> "APPROVED";
            case 3 -> "REJECTED";
            case 4 -> "CANCELLED";
            default -> String.valueOf(status);
        };
    }

    private Integer parseStatus(String status) {
        if (status == null || status.isBlank()) return null;
        return switch (status.toUpperCase()) {
            case "PENDING", "1" -> 1;
            case "APPROVED", "2" -> 2;
            case "REJECTED", "3" -> 3;
            case "CANCELLED", "4" -> 4;
            default -> throw new BusinessException("报名状态无效");
        };
    }

    private Registration lockRegistration(Long id) {
        return this.getOne(new LambdaQueryWrapper<Registration>().eq(Registration::getId, id).last("FOR UPDATE"));
    }

    private void changeParticipants(Long itemId, int change) {
        String update = change > 0 ? "current_participants = current_participants + 1"
                : "current_participants = GREATEST(current_participants - 1, 0)";
        sportItemService.update(new LambdaUpdateWrapper<SportItem>().eq(SportItem::getId, itemId).setSql(update));
    }
}
