package com.sports.security;

import com.sports.modules.match.controller.SportMatchController;
import com.sports.modules.match.service.MatchPlanningService;
import com.sports.modules.match.service.SportMatchService;
import com.sports.modules.event.service.EventAccess;
import com.sports.modules.result.controller.CompetitionResultController;
import com.sports.modules.result.service.CompetitionResultService;
import com.sports.modules.schedule.controller.ScheduleController;
import com.sports.modules.schedule.dto.AutoScheduleDTO;
import com.sports.modules.schedule.dto.ScheduleParticipantScoreDTO;
import com.sports.modules.schedule.service.AutoScheduleService;
import com.sports.modules.schedule.service.ScheduleParticipantService;
import com.sports.modules.schedule.service.ScheduleService;
import com.sports.modules.sportitem.service.ProjectCoachAccess;
import com.sports.modules.system.controller.UserController;
import com.sports.modules.system.dto.UserDTO;
import com.sports.modules.system.dto.UserQueryDTO;
import com.sports.modules.system.service.SysUserService;
import com.sports.security.domain.LoginUser;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.core.context.SecurityContextHolder;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class StaffWorkspaceAuthorizationTest {
    @Configuration @EnableMethodSecurity static class SecurityConfig {}
    private AnnotationConfigApplicationContext context;
    private SportMatchService matches;
    private ScheduleService schedules;
    private AutoScheduleService autoSchedules;
    private ScheduleParticipantService participantService;
    private CompetitionResultService results;
    private SysUserService users;

    @BeforeEach void setup() {
        matches = mock(SportMatchService.class);
        schedules = mock(ScheduleService.class);
        autoSchedules = mock(AutoScheduleService.class);
        participantService = mock(ScheduleParticipantService.class);
        results = mock(CompetitionResultService.class);
        users = mock(SysUserService.class);
        context = new AnnotationConfigApplicationContext();
        context.register(SecurityConfig.class);
        context.registerBean(UserController.class, () -> new UserController(users));
        context.registerBean(SportMatchController.class, () -> new SportMatchController(matches,
                mock(MatchPlanningService.class), mock(EventAccess.class), mock(ProjectCoachAccess.class), mock(JdbcTemplate.class)));
        context.registerBean(ScheduleController.class, () -> new ScheduleController(schedules, autoSchedules,
                participantService, matches, mock(ProjectCoachAccess.class)));
        context.registerBean(CompetitionResultController.class, () -> new CompetitionResultController(
                results, mock(ProjectCoachAccess.class)));
        context.refresh();
    }
    @AfterEach void teardown() { SecurityContextHolder.clearContext(); context.close(); }
    private void login(String role) {
        var user = new LoginUser(); user.setUserId(1L); user.setRole(role); user.setStatus(1);
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(user, null, user.getAuthorities()));
    }
    @Test
    void onlySystemAdminCanReadOrMutateUsers() {
        login("ADMIN");
        var query = new UserQueryDTO();
        context.getBean(UserController.class).pageUsers(query);
        verify(users).pageUsers(query);

        for (String role : new String[]{"EVENT_ADMIN", "TEACHER", "STUDENT"}) {
            login(role);
            assertThrows(AccessDeniedException.class, () -> context.getBean(UserController.class).pageUsers(new UserQueryDTO()));
            assertThrows(AccessDeniedException.class, () -> context.getBean(UserController.class).createUser(new UserDTO()));
        }
    }
    @ParameterizedTest @ValueSource(strings = {"ADMIN", "EVENT_ADMIN", "TEACHER"})
    void staffCanReadMatchesWorkspace(String role) {
        login(role);
        context.getBean(SportMatchController.class).pageMatches(1, 10, null, null, null, null, null, null, false);
        verify(matches).pageMatches(1, 10, null, null, null, null, null, null, false);
    }
    @ParameterizedTest @ValueSource(strings = {"ADMIN", "TEACHER", "STUDENT"})
    void onlyEventOrganizerMayReachMatchImporterAndAutoSchedule(String role) {
        login(role);
        assertThrows(AccessDeniedException.class, () -> context.getBean(SportMatchController.class).importMatches(
                1L, new MockMultipartFile("file", new byte[0])));
        var dto = new AutoScheduleDTO();
        dto.setEventId(1L);
        assertThrows(AccessDeniedException.class, () -> context.getBean(ScheduleController.class).autoArrange(dto));
        assertThrows(AccessDeniedException.class, () -> context.getBean(ScheduleController.class)
                .changePublication(1L, null, null, true));
        verifyNoInteractions(matches, autoSchedules, schedules);
    }
    @Test void eventOrganizerCanTriggerAutoScheduleWhileTeacherStartsMatches() {
        login("EVENT_ADMIN");
        var dto = new AutoScheduleDTO();
        dto.setEventId(1L);
        context.getBean(ScheduleController.class).autoArrange(dto);
        verify(autoSchedules).autoArrange(dto);
        assertThrows(AccessDeniedException.class, () -> context.getBean(ScheduleController.class).startMatch(10L));

        login("TEACHER");
        context.getBean(ScheduleController.class).startMatch(10L);
        verify(schedules).startMatch(10L);
        var scoreList = java.util.List.of(new ScheduleParticipantScoreDTO());
        context.getBean(ScheduleController.class).saveParticipantScores(10L, scoreList);
        verify(participantService).saveBatchScores(10L, scoreList);
    }
    @Test void onlyProjectOwnerTeacherCanPublishAndDeleteAndOrganizerCanWithdraw() {
        login("TEACHER");
        context.getBean(CompetitionResultController.class).changeProjectPublication(1L, 2L, true);
        verify(results).changeProjectPublication(1L, 2L, true);
        context.getBean(CompetitionResultController.class).changePublication(9L, false);
        verify(results).changePublication(9L, false);
        context.getBean(CompetitionResultController.class).deleteResult(9L);
        verify(results).deleteResult(9L);
        MockMultipartFile file = new MockMultipartFile("file", new byte[0]);
        context.getBean(CompetitionResultController.class).importResults(file, 1L, 2L);
        verify(results).importResults(1L, 2L, file);

        login("EVENT_ADMIN");
        context.getBean(CompetitionResultController.class).changeProjectPublication(1L, 2L, false);
        verify(results).changeProjectPublication(1L, 2L, false);
        context.getBean(CompetitionResultController.class).changePublication(9L, false);
        verify(results, times(2)).changePublication(9L, false);
        assertThrows(AccessDeniedException.class,
                () -> context.getBean(CompetitionResultController.class).deleteResult(9L));
        assertThrows(AccessDeniedException.class,
                () -> context.getBean(CompetitionResultController.class).importResults(file, 1L, 2L));

        for (String role : new String[]{"ADMIN", "STUDENT"}) {
            login(role);
            assertThrows(AccessDeniedException.class,
                    () -> context.getBean(CompetitionResultController.class).changeProjectPublication(1L, 2L, true));
            assertThrows(AccessDeniedException.class,
                    () -> context.getBean(CompetitionResultController.class).changePublication(9L, true));
            assertThrows(AccessDeniedException.class,
                    () -> context.getBean(CompetitionResultController.class).deleteResult(9L));
            assertThrows(AccessDeniedException.class,
                    () -> context.getBean(CompetitionResultController.class).importResults(file, 1L, 2L));
        }
    }
    @ParameterizedTest @ValueSource(strings = {"STUDENT", "TEACHER", "EVENT_ADMIN", "ADMIN"})
    void allAuthenticatedRolesCanReadPublishedResults(String role) {
        login(role);
        context.getBean(CompetitionResultController.class).listPublishedProjects();
        verify(results).listPublishedProjects();
        when(results.pagePublishedResults(1, 20, 1L, 2L, "STUDENT".equals(role) ? 1L : null))
                .thenReturn(new com.baomidou.mybatisplus.extension.plugins.pagination.Page<>());
        context.getBean(CompetitionResultController.class).pagePublishedResults(1L, 2L, 1, 20);
        verify(results).pagePublishedResults(1, 20, 1L, 2L, "STUDENT".equals(role) ? 1L : null);
    }
    @Test void studentsCannotReadStaffWorkspace() {
        login("STUDENT");
        assertThrows(AccessDeniedException.class, () -> context.getBean(UserController.class).pageUsers(new UserQueryDTO()));
        assertThrows(AccessDeniedException.class, () -> context.getBean(SportMatchController.class)
                .pageMatches(1, 10, null, null, null, null, null, null, false));
    }
}
