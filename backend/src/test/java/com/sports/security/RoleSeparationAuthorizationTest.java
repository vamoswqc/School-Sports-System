package com.sports.security;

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
import org.junit.jupiter.api.AfterEach;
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
    @Mock RegistrationMapper registrationMapper;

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
                eventService, roster, eventAccess, sportItemService, jdbcTemplate, collegeQuota, sysUserService, colleges);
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
        BusinessException ex2 = assertThrows(BusinessException.class,
                () -> service.reviewRegistration(100L, "APPROVED", null));
        assertEquals(403, ex2.getCode());
        assertTrue(ex2.getMessage().contains("公开自由赛"));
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
    void plainTeacherCannotQueryOrExportRegistrations() {
        RegistrationServiceImpl service = new RegistrationServiceImpl(
                eventService, roster, eventAccess, sportItemService, jdbcTemplate, collegeQuota, sysUserService, colleges);
        ReflectionTestUtils.setField(service, "baseMapper", registrationMapper);

        authenticate(5L, "TEACHER", 1L);
        when(colleges.isResponsibleTeacher(5L, 1L, false)).thenReturn(false);

        assertEquals(403, assertThrows(BusinessException.class,
                () -> service.pageRegistrations(1, 10, null, null, null)).getCode());
        assertEquals(403, assertThrows(BusinessException.class,
                () -> service.exportRegistrations(1L, null, null)).getCode());
    }
}
