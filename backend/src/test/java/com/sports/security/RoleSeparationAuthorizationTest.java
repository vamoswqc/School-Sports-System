package com.sports.security;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.sports.common.exception.BusinessException;
import com.sports.modules.event.entity.Event;
import com.sports.modules.event.service.EventAccess;
import com.sports.modules.event.service.EventService;
import com.sports.modules.news.entity.News;
import com.sports.modules.news.service.impl.NewsServiceImpl;
import com.sports.modules.registration.entity.Registration;
import com.sports.modules.registration.mapper.RegistrationMapper;
import com.sports.modules.registration.service.CollegeQuota;
import com.sports.modules.registration.service.RegistrationRoster;
import com.sports.modules.registration.service.impl.RegistrationServiceImpl;
import com.sports.modules.sportitem.service.ProjectCoachAccess;
import com.sports.modules.sportitem.service.SportItemService;
import com.sports.modules.system.service.CollegeDirectory;
import com.sports.modules.system.service.SysUserService;
import com.sports.security.domain.LoginUser;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class RoleSeparationAuthorizationTest {

    @Mock EventService eventService;
    @Mock RegistrationRoster roster;
    @Mock EventAccess eventAccess;
    @Mock SportItemService sportItemService;
    @Mock JdbcTemplate jdbcTemplate;
    @Mock CollegeQuota collegeQuota;
    @Mock SysUserService sysUserService;
    @Mock CollegeDirectory colleges;
    @Mock ProjectCoachAccess projectCoaches;
    @Mock RegistrationMapper registrationMapper;

    @BeforeAll
    static void initMybatisLambdaCache() {
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ""), Registration.class);
    }

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    private void authenticate(Long userId, String role, Long collegeId) {
        LoginUser user = new LoginUser();
        user.setUserId(userId);
        user.setUsername(role.toLowerCase() + userId);
        user.setRole(role);
        user.setCollegeId(collegeId);
        user.setStatus(1);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(user, null, user.getAuthorities()));
    }

    private Set<String> authoritiesOf(String role) {
        LoginUser user = new LoginUser();
        user.setRole(role);
        return user.getAuthorities().stream().map(GrantedAuthority::getAuthority).collect(Collectors.toSet());
    }

    @Test
    void systemAdminAndEventOrganizerHaveSeparatedAuthorities() {
        Set<String> adminAuth = authoritiesOf("ADMIN");
        assertTrue(adminAuth.contains("ROLE_SUPER_ADMIN"));
        assertTrue(adminAuth.contains("ROLE_SYS_ADMIN"));
        assertFalse(adminAuth.contains("ROLE_EVENT_ADMIN"));
        assertFalse(adminAuth.contains("ROLE_ADMIN"));

        Set<String> organizerAuth = authoritiesOf("EVENT_ADMIN");
        assertEquals(Set.of("ROLE_EVENT_ADMIN"), organizerAuth);
    }

    @Test
    void onlyEventOrganizerCanAssignSportsDepartmentProjectOwner() {
        ProjectCoachAccess access = new ProjectCoachAccess(jdbcTemplate);

        authenticate(1L, "ADMIN", null);
        assertEquals(403, assertThrows(BusinessException.class, () -> access.assign(10L, 2L)).getCode());

        authenticate(2L, "TEACHER", 1L);
        assertEquals(403, assertThrows(BusinessException.class, () -> access.assign(10L, 3L)).getCode());

        authenticate(4L, "EVENT_ADMIN", null);
        when(jdbcTemplate.queryForObject(anyString(), eq(Long.class), eq(99L))).thenReturn(0L);
        BusinessException nonPe = assertThrows(BusinessException.class, () -> access.assign(10L, 99L));
        assertTrue(nonPe.getMessage().contains("体育学院或体育部"));

        when(jdbcTemplate.queryForObject(anyString(), eq(Long.class), eq(5L))).thenReturn(1L);
        assertDoesNotThrow(() -> access.assign(10L, 5L));
        verify(jdbcTemplate).update("UPDATE sport_item SET responsible_coach_id=? WHERE id=? AND is_deleted=0", 5L, 10L);
    }

    @Test
    void dualTrackRegistrationReviewRejectsCrossTrackReviewer() {
        RegistrationServiceImpl service = new RegistrationServiceImpl(
                eventService, roster, eventAccess, sportItemService, jdbcTemplate, collegeQuota, sysUserService, colleges, projectCoaches);
        ReflectionTestUtils.setField(service, "baseMapper", registrationMapper);

        Registration reg = new Registration();
        reg.setId(100L);
        reg.setEventId(10L);
        reg.setSportItemId(20L);
        reg.setCollegeId(1L);
        reg.setStatus(1);
        when(registrationMapper.selectById(100L)).thenReturn(reg);
        when(registrationMapper.selectOne(any(), anyBoolean())).thenReturn(reg);

        Event collegeEvent = new Event();
        collegeEvent.setId(10L);
        collegeEvent.setStatus(EventAccess.REGISTRATION);
        collegeEvent.setParticipationScope(EventAccess.COLLEGE);
        when(eventAccess.lockActive(10L)).thenReturn(collegeEvent);

        authenticate(2L, "EVENT_ADMIN", null);
        BusinessException ex1 = assertThrows(BusinessException.class,
                () -> service.reviewRegistration(100L, "APPROVED", null));
        assertEquals(403, ex1.getCode());
        assertTrue(ex1.getMessage().contains("学院代表赛"));

        Event openEvent = new Event();
        openEvent.setId(10L);
        openEvent.setStatus(EventAccess.REGISTRATION);
        openEvent.setParticipationScope(EventAccess.OPEN);
        when(eventAccess.lockActive(10L)).thenReturn(openEvent);

        authenticate(3L, "TEACHER", 1L);
        doThrow(new BusinessException(403, "只能操作本人负责项目的赛务与成绩"))
                .when(projectCoaches).requireAssigned(20L);
        BusinessException ex2 = assertThrows(BusinessException.class,
                () -> service.reviewRegistration(100L, "APPROVED", null));
        assertEquals(403, ex2.getCode());
        verify(projectCoaches).requireAssigned(20L);
    }

    @Test
    void systemAdminCannotPublishEventScopedNews() {
        NewsServiceImpl service = new NewsServiceImpl(eventService, sysUserService);
        authenticate(1L, "ADMIN", null);

        News eventNews = new News();
        eventNews.setTitle("赛事通知");
        eventNews.setType("NOTICE");
        eventNews.setEventId(10L);
        eventNews.setContent("测试内容");

        BusinessException ex = assertThrows(BusinessException.class, () -> service.saveNews(null, eventNews, true));
        assertEquals(403, ex.getCode());
        assertTrue(ex.getMessage().contains("平台系统公告"));
    }

    @Test
    void eventOrganizerCannotManageSystemScopedNews() {
        NewsServiceImpl service = new NewsServiceImpl(eventService, sysUserService);
        authenticate(2L, "EVENT_ADMIN", null);

        News systemNews = new News();
        systemNews.setTitle("系统维护通知");
        systemNews.setType("NOTICE");
        systemNews.setContent("测试内容");

        BusinessException ex = assertThrows(BusinessException.class, () -> service.saveNews(null, systemNews, true));
        assertEquals(403, ex.getCode());
        assertTrue(ex.getMessage().contains("赛事资讯"));
    }

    @Test
    void plainAndProjectTeachersCanReadScopedRegistrations() {
        RegistrationServiceImpl service = new RegistrationServiceImpl(
                eventService, roster, eventAccess, sportItemService, jdbcTemplate, collegeQuota, sysUserService, colleges, projectCoaches);
        ReflectionTestUtils.setField(service, "baseMapper", registrationMapper);

        // 普通教师（有所属学院）可只读查询本院报名与本院已通过名单
        authenticate(5L, "TEACHER", 1L);
        when(colleges.isResponsibleTeacher(5L, 1L, false)).thenReturn(false);
        when(projectCoaches.managedOrHistoricalProjectIds(5L)).thenReturn(java.util.List.of());
        when(registrationMapper.selectPage(any(), any())).thenReturn(new com.baomidou.mybatisplus.extension.plugins.pagination.Page<>());

        assertDoesNotThrow(() -> service.pageRegistrations(1, 10, null, null, null));
        verify(registrationMapper, times(1)).selectPage(any(), any());

        // 项目负责人（非学院负责人）也可只读查询负责项目与本院已通过名单
        when(projectCoaches.managedOrHistoricalProjectIds(5L)).thenReturn(java.util.List.of(20L));
        assertDoesNotThrow(() -> service.pageRegistrations(1, 10, null, 20L, null));
        verify(registrationMapper, times(2)).selectPage(any(), any());

        // 无所属学院且无负责项目的教师返回空列表而不报错
        authenticate(6L, "TEACHER", null);
        when(colleges.isResponsibleTeacher(6L, null, false)).thenReturn(false);
        when(projectCoaches.managedOrHistoricalProjectIds(6L)).thenReturn(java.util.List.of());
        var emptyPage = service.pageRegistrations(1, 10, null, null, null);
        assertEquals(0L, emptyPage.getTotal());
        assertTrue(emptyPage.getRecords().isEmpty());

        // PUBLIC 范围：任何教师均可查已通过公示名单，不能偷窥待审核，且脱敏手机号与审核备注
        var publicReg = new Registration();
        publicReg.setId(201L);
        publicReg.setEventId(10L);
        publicReg.setSportItemId(20L);
        publicReg.setUserId(40L);
        publicReg.setStatus(2);
        publicReg.setRemark("个人备注");
        publicReg.setReviewRemark("内部审核备注");
        var mockUser = new com.sports.modules.system.entity.SysUser();
        mockUser.setId(40L);
        mockUser.setRealName("张三");
        mockUser.setPhone("13800001111");
        var pageResult = new com.baomidou.mybatisplus.extension.plugins.pagination.Page<Registration>(1, 10, 1);
        pageResult.setRecords(java.util.List.of(publicReg));
        when(registrationMapper.selectPage(any(), any())).thenReturn(pageResult);
        when(eventService.listByIds(any())).thenReturn(java.util.List.of());
        when(sportItemService.listByIds(any())).thenReturn(java.util.List.of());
        when(sysUserService.listByIds(any())).thenReturn(java.util.List.of(mockUser));
        when(roster.members(201L)).thenReturn(java.util.List.of());

        var pubPage = service.pageRegistrations(1, 10, null, null, null, "PUBLIC");
        assertEquals(1, pubPage.getRecords().size());
        assertNull(pubPage.getRecords().get(0).getPhone());
        assertNull(pubPage.getRecords().get(0).getAuditRemark());
        assertNull(pubPage.getRecords().get(0).getRemark());
        assertFalse(pubPage.getRecords().get(0).isCanReview());

        var pendingPeek = service.pageRegistrations(1, 10, null, null, "PENDING", "PUBLIC");
        assertEquals(0L, pendingPeek.getTotal());

        // COLLEGE 范围：从未担任学院负责人（无历史审核记录）返回 403
        when(colleges.hasHistoricalCollegeReviews(6L)).thenReturn(false);
        assertEquals(403, assertThrows(BusinessException.class,
                () -> service.pageRegistrations(1, 10, null, null, null, "COLLEGE")).getCode());

        // COLLEGE 范围：卸任的历史学院负责人可只读回看自己审核过的记录，但仍不能审核新报名
        when(colleges.hasHistoricalCollegeReviews(6L)).thenReturn(true);
        var histPage = service.pageRegistrations(1, 10, null, null, null, "COLLEGE");
        assertEquals(1, histPage.getRecords().size());
        assertFalse(histPage.getRecords().get(0).isCanReview());

        // PROJECT 范围：非项目负责人返回空列表
        var emptyProj = service.pageRegistrations(1, 10, null, null, null, "PROJECT");
        assertEquals(0L, emptyProj.getTotal());

        // 学生仅允许查询 PUBLIC 公示参赛名单（脱敏），非 PUBLIC 范围返回 403
        authenticate(99L, "STUDENT", 1L);
        var studentPubPage = service.pageRegistrations(1, 10, null, null, null, "PUBLIC");
        assertEquals(1, studentPubPage.getRecords().size());
        assertNull(studentPubPage.getRecords().get(0).getPhone());
        assertFalse(studentPubPage.getRecords().get(0).isCanReview());
        assertEquals(403, assertThrows(BusinessException.class,
                () -> service.pageRegistrations(1, 10, null, null, null, null)).getCode());
        assertEquals(403, assertThrows(BusinessException.class,
                () -> service.pageRegistrations(1, 10, null, null, null, "COLLEGE")).getCode());
    }

    @Test
    void nonLeadTeachersCanReadTheirCollegeScope() {
        RegistrationServiceImpl service = new RegistrationServiceImpl(
                eventService, roster, eventAccess, sportItemService, jdbcTemplate, collegeQuota, sysUserService, colleges, projectCoaches);
        ReflectionTestUtils.setField(service, "baseMapper", registrationMapper);

        // 非现任负责人的普通教师也能只读查看本院学院代表赛报名
        authenticate(5L, "TEACHER", 1L);
        when(colleges.isResponsibleTeacher(5L, 1L, false)).thenReturn(false);
        when(colleges.hasHistoricalCollegeReviews(5L)).thenReturn(false);
        when(projectCoaches.managedOrHistoricalProjectIds(5L)).thenReturn(java.util.List.of());
        when(registrationMapper.selectPage(any(), any())).thenReturn(new com.baomidou.mybatisplus.extension.plugins.pagination.Page<>());

        var page = assertDoesNotThrow(() -> service.pageRegistrations(1, 10, null, null, null, "COLLEGE"));
        assertEquals(0L, page.getTotal());
        verify(registrationMapper).selectPage(any(), any());
    }

    @Test
    void projectLeadCanReviewOwnOpenRegistration() {
        RegistrationServiceImpl service = new RegistrationServiceImpl(
                eventService, roster, eventAccess, sportItemService, jdbcTemplate, collegeQuota, sysUserService, colleges, projectCoaches);
        ReflectionTestUtils.setField(service, "baseMapper", registrationMapper);

        Registration reg = new Registration();
        reg.setId(100L);
        reg.setEventId(10L);
        reg.setSportItemId(20L);
        reg.setCollegeId(1L);
        reg.setStatus(1);
        when(registrationMapper.selectById(100L)).thenReturn(reg);
        when(registrationMapper.selectOne(any(), anyBoolean())).thenReturn(reg);
        Event openEvent = new Event();
        openEvent.setId(10L);
        openEvent.setStatus(EventAccess.REGISTRATION);
        openEvent.setParticipationScope(EventAccess.OPEN);
        when(eventAccess.lockActive(10L)).thenReturn(openEvent);

        authenticate(3L, "TEACHER", 1L);
        service.reviewRegistration(100L, "APPROVED", null);

        assertEquals(2, reg.getStatus());
        assertEquals(3L, reg.getReviewerId());
        verify(projectCoaches).requireAssigned(20L);
    }

    @Test
    void projectLeadGetsCanReviewForOwnPendingOpenRegistration() {
        RegistrationServiceImpl service = new RegistrationServiceImpl(
                eventService, roster, eventAccess, sportItemService, jdbcTemplate, collegeQuota, sysUserService, colleges, projectCoaches);
        ReflectionTestUtils.setField(service, "baseMapper", registrationMapper);
        authenticate(3L, "TEACHER", 1L);
        when(colleges.isResponsibleTeacher(3L, 1L, false)).thenReturn(false);
        when(colleges.hasHistoricalCollegeReviews(3L)).thenReturn(false);
        when(projectCoaches.managedOrHistoricalProjectIds(3L)).thenReturn(java.util.List.of(20L));

        Registration reg = new Registration();
        reg.setId(100L);
        reg.setEventId(10L);
        reg.setSportItemId(20L);
        reg.setUserId(40L);
        reg.setCollegeId(1L);
        reg.setStatus(1);
        var page = new com.baomidou.mybatisplus.extension.plugins.pagination.Page<Registration>(1, 10, 1);
        page.setRecords(java.util.List.of(reg));
        when(registrationMapper.selectPage(any(), any())).thenReturn(page);

        Event openEvent = new Event();
        openEvent.setId(10L);
        openEvent.setName("公开赛");
        openEvent.setStatus(EventAccess.REGISTRATION);
        openEvent.setParticipationScope(EventAccess.OPEN);
        when(eventService.listByIds(any())).thenReturn(java.util.List.of(openEvent));
        var item = new com.sports.modules.sportitem.entity.SportItem();
        item.setId(20L);
        item.setName("男子100米");
        item.setResponsibleCoachId(3L);
        when(sportItemService.listByIds(any())).thenReturn(java.util.List.of(item));
        var user = new com.sports.modules.system.entity.SysUser();
        user.setId(40L);
        user.setRealName("张三");
        when(sysUserService.listByIds(any())).thenReturn(java.util.List.of(user));
        when(roster.members(100L)).thenReturn(java.util.List.of());

        var result = service.pageRegistrations(1, 10, null, 20L, "PENDING", "PROJECT");

        assertEquals(1, result.getRecords().size());
        assertTrue(result.getRecords().get(0).isCanReview());
    }

    @Test
    void projectLeadCanBatchReviewOwnOpenRegistrations() {
        RegistrationServiceImpl service = new RegistrationServiceImpl(
                eventService, roster, eventAccess, sportItemService, jdbcTemplate, collegeQuota, sysUserService, colleges, projectCoaches);
        ReflectionTestUtils.setField(service, "baseMapper", registrationMapper);

        Registration reg = new Registration();
        reg.setId(100L);
        reg.setEventId(10L);
        reg.setSportItemId(20L);
        reg.setCollegeId(1L);
        reg.setStatus(1);
        when(registrationMapper.selectBatchIds(any())).thenReturn(java.util.List.of(reg));
        when(registrationMapper.selectById(100L)).thenReturn(reg);
        when(registrationMapper.selectOne(any(), anyBoolean())).thenReturn(reg);
        Event openEvent = new Event();
        openEvent.setId(10L);
        openEvent.setStatus(EventAccess.REGISTRATION);
        openEvent.setParticipationScope(EventAccess.OPEN);
        when(eventAccess.lockActive(10L)).thenReturn(openEvent);

        authenticate(3L, "TEACHER", 1L);
        service.reviewBatch(java.util.List.of(100L), "APPROVED", null);

        assertEquals(2, reg.getStatus());
        verify(projectCoaches).requireAssigned(20L);
    }
}
