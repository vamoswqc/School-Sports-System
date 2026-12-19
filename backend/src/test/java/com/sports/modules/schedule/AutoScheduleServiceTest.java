package com.sports.modules.schedule;

import com.sports.common.exception.BusinessException;
import com.sports.modules.event.entity.Event;
import com.sports.modules.event.service.EventAccess;
import com.sports.modules.match.entity.SportMatch;
import com.sports.modules.match.mapper.SportMatchMapper;
import com.sports.modules.registration.entity.Registration;
import com.sports.modules.registration.mapper.RegistrationMapper;
import com.sports.modules.schedule.dto.AutoScheduleDTO;
import com.sports.modules.schedule.entity.Schedule;
import com.sports.modules.schedule.mapper.ScheduleMapper;
import com.sports.modules.schedule.service.AutoScheduleService;
import com.sports.modules.schedule.vo.AutoScheduleResultVO;
import com.sports.modules.sportitem.entity.SportItem;
import com.sports.modules.sportitem.service.ProjectCoachAccess;
import com.sports.modules.sportitem.service.SportItemService;
import com.sports.security.domain.LoginUser;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AutoScheduleServiceTest {

    @Mock EventAccess eventAccess;
    @Mock SportItemService sportItemService;
    @Mock ScheduleMapper scheduleMapper;
    @Mock SportMatchMapper sportMatchMapper;
    @Mock RegistrationMapper registrationMapper;
    @Mock ProjectCoachAccess projectCoaches;
    @Mock JdbcTemplate jdbcTemplate;

    private AutoScheduleService service;

    @BeforeEach
    void setup() {
        service = new AutoScheduleService(eventAccess, sportItemService, scheduleMapper,
                sportMatchMapper, registrationMapper, projectCoaches, jdbcTemplate);
    }

    @AfterEach
    void clearContext() {
        SecurityContextHolder.clearContext();
    }

    private void loginAs(String role) {
        LoginUser user = new LoginUser();
        user.setUserId(10L);
        user.setUsername("user10");
        user.setRole(role);
        user.setStatus(1);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(user, null, user.getAuthorities()));
    }

    private Event closedEvent() {
        Event event = new Event();
        event.setId(1L);
        event.setName("春季运动会");
        event.setStatus(EventAccess.REGISTRATION);
        event.setRegEndDate(LocalDate.now().minusDays(1));
        event.setStartDate(LocalDate.now().plusDays(1));
        event.setEndDate(LocalDate.now().plusDays(2));
        event.setLocation("校体育中心");
        return event;
    }

    @Test
    void rejectsNonOrganizerOrOpenRegistrationOrPendingReviews() {
        loginAs("TEACHER");
        AutoScheduleDTO dto = new AutoScheduleDTO();
        dto.setEventId(1L);
        assertEquals(403, assertThrows(BusinessException.class, () -> service.autoArrange(dto)).getCode());

        loginAs("EVENT_ADMIN");
        Event openReg = closedEvent();
        openReg.setRegEndDate(LocalDate.now());
        when(eventAccess.lockActive(1L)).thenReturn(openReg);
        assertTrue(assertThrows(BusinessException.class, () -> service.autoArrange(dto))
                .getMessage().contains("报名截止"));

        Event closed = closedEvent();
        when(eventAccess.lockActive(1L)).thenReturn(closed);
        when(jdbcTemplate.queryForObject(contains("status=1"), eq(Long.class), eq(1L))).thenReturn(2L);
        assertTrue(assertThrows(BusinessException.class, () -> service.autoArrange(dto))
                .getMessage().contains("待审核报名"));
    }

    @Test
    void arrangesSchedulesAndFirstRoundMatchesWithoutAthleteOrRefereeOrVenueConflicts() {
        loginAs("EVENT_ADMIN");
        Event event = closedEvent();
        when(eventAccess.lockActive(1L)).thenReturn(event);
        when(jdbcTemplate.queryForObject(contains("status=1"), eq(Long.class), eq(1L))).thenReturn(0L);
        when(scheduleMapper.selectList(any())).thenReturn(List.of());

        SportItem ball = new SportItem();
        ball.setId(101L);
        ball.setEventId(1L);
        ball.setName("羽毛球单打");
        ball.setType("BALL");
        ball.setScoreType("WIN_LOSS");
        ball.setRequiresMatch(true);
        ball.setStatus(1);

        SportItem track = new SportItem();
        track.setId(102L);
        track.setEventId(1L);
        track.setName("男子100米");
        track.setType("TRACK");
        track.setScoreType("TIME");
        track.setRequiresMatch(false);
        track.setStatus(1);

        SportItem emptyItem = new SportItem();
        emptyItem.setId(103L);
        emptyItem.setEventId(1L);
        emptyItem.setName("跳远");
        emptyItem.setType("FIELD");
        emptyItem.setScoreType("DISTANCE");
        emptyItem.setRequiresMatch(false);
        emptyItem.setStatus(1);

        when(sportItemService.list(any(com.baomidou.mybatisplus.core.conditions.Wrapper.class))).thenReturn(List.of(ball, track, emptyItem));

        Registration r1 = reg(1L, 101L, 201L);
        Registration r2 = reg(2L, 101L, 202L);
        Registration r3 = reg(3L, 101L, 203L); // odd -> bye warning
        Registration r4 = reg(4L, 102L, 201L); // 201 also in ball -> must not overlap ball slot
        Registration r5 = reg(5L, 102L, 204L);
        when(registrationMapper.selectList(any())).thenReturn(List.of(r1, r2, r3, r4, r5));

        when(jdbcTemplate.queryForList(contains("registration_member"), any(Object[].class)))
                .thenReturn(List.of());
        when(jdbcTemplate.queryForList(contains("FROM sys_user"), any(Object[].class)))
                .thenReturn(List.of(
                        Map.of("id", 201L, "name", "学生甲"),
                        Map.of("id", 202L, "name", "学生乙"),
                        Map.of("id", 203L, "name", "学生丙"),
                        Map.of("id", 204L, "name", "学生丁")));

        when(projectCoaches.coaches()).thenReturn(List.of(
                new ProjectCoachAccess.Coach(301L, "张教练", "teacher1", "体育部"),
                new ProjectCoachAccess.Coach(302L, "李教练", "teacher2", "体育学院")));

        doAnswer(inv -> {
            Schedule s = inv.getArgument(0);
            s.setId(s.getSportItemId() * 10);
            return 1;
        }).when(scheduleMapper).insert(any(Schedule.class));

        AutoScheduleDTO dto = new AutoScheduleDTO();
        dto.setEventId(1L);
        dto.setSlotMinutes(45);
        dto.setBreakMinutes(15);
        dto.setDayStart(LocalTime.of(8, 30));
        dto.setDayEnd(LocalTime.of(18, 0));

        AutoScheduleResultVO result = service.autoArrange(dto);

        assertEquals(2, result.schedulesCreated());
        assertEquals(1, result.matchesCreated());
        assertEquals(2, result.scheduledItems());
        assertEquals(1, result.skippedItems().size());
        assertEquals("跳远", result.skippedItems().get(0).sportItemName());
        assertTrue(result.warnings().stream().anyMatch(w -> w.contains("轮空") && w.contains("自动进入下一轮")));

        ArgumentCaptor<Schedule> scheduleCaptor = ArgumentCaptor.forClass(Schedule.class);
        verify(scheduleMapper, times(2)).insert(scheduleCaptor.capture());
        List<Schedule> created = scheduleCaptor.getAllValues();
        for (Schedule s : created) {
            assertFalse(Boolean.TRUE.equals(s.getPublished()));
            assertFalse(Boolean.TRUE.equals(s.getMatchesPublished()));
            assertNotNull(s.getRefereeId());
            assertNotNull(s.getReferee());
        }
        // Two schedules should use distinct referees due to load balancing and non-overlap
        assertNotEquals(created.get(0).getRefereeId(), created.get(1).getRefereeId());

        ArgumentCaptor<SportMatch> matchCaptor = ArgumentCaptor.forClass(SportMatch.class);
        verify(sportMatchMapper, times(1)).insert(matchCaptor.capture());
        assertEquals(101L, matchCaptor.getValue().getSportItemId());
    }

    @Test
    void arrangesRoundRobinWithOddCountAndMultiPartyHeatParticipants() {
        loginAs("EVENT_ADMIN");
        Event event = closedEvent();
        when(eventAccess.lockActive(1L)).thenReturn(event);
        when(jdbcTemplate.queryForObject(contains("status=1"), eq(Long.class), eq(1L))).thenReturn(0L);
        when(scheduleMapper.selectList(any())).thenReturn(List.of());

        SportItem robin = new SportItem();
        robin.setId(111L);
        robin.setEventId(1L);
        robin.setName("三人篮球单循环");
        robin.setType("BALL");
        robin.setScoreType("WIN_LOSS");
        robin.setCompetitionFormat("ROUND_ROBIN");
        robin.setStatus(1);

        SportItem multiParty = new SportItem();
        multiParty.setId(112L);
        multiParty.setEventId(1L);
        multiParty.setName("四队拔河同场积分");
        multiParty.setType("OTHER");
        multiParty.setScoreType("SCORE");
        multiParty.setCompetitionFormat("MULTI_PARTY");
        multiParty.setStatus(1);

        when(sportItemService.list(any(com.baomidou.mybatisplus.core.conditions.Wrapper.class)))
                .thenReturn(List.of(robin, multiParty));

        Registration r1 = reg(1L, 111L, 201L);
        Registration r2 = reg(2L, 111L, 202L);
        Registration r3 = reg(3L, 111L, 203L);
        Registration r4 = reg(4L, 112L, 204L);
        Registration r5 = reg(5L, 112L, 205L);
        Registration r6 = reg(6L, 112L, 206L);
        when(registrationMapper.selectList(any())).thenReturn(List.of(r1, r2, r3, r4, r5, r6));
        when(jdbcTemplate.queryForList(contains("registration_member"), any(Object[].class))).thenReturn(List.of());
        when(jdbcTemplate.queryForList(contains("FROM sys_user"), any(Object[].class))).thenReturn(List.of(
                Map.of("id", 201L, "name", "队A"), Map.of("id", 202L, "name", "队B"),
                Map.of("id", 203L, "name", "队C"), Map.of("id", 204L, "name", "队D"),
                Map.of("id", 205L, "name", "队E"), Map.of("id", 206L, "name", "队F")));
        when(projectCoaches.coaches()).thenReturn(List.of(
                new ProjectCoachAccess.Coach(301L, "张教练", "teacher1", "体育部"),
                new ProjectCoachAccess.Coach(302L, "李教练", "teacher2", "体育学院")));

        doAnswer(inv -> {
            Schedule s = inv.getArgument(0);
            s.setId(s.getSportItemId() * 100 + s.getRoundNo());
            return 1;
        }).when(scheduleMapper).insert(any(Schedule.class));

        AutoScheduleDTO dto = new AutoScheduleDTO();
        dto.setEventId(1L);
        AutoScheduleResultVO result = service.autoArrange(dto);

        // Round-robin of 3 teams -> 3 rounds * 1 match/round = 3 schedules & 3 matches; multi-party -> 1 schedule
        assertEquals(4, result.schedulesCreated());
        assertEquals(3, result.matchesCreated());
        assertEquals(2, result.scheduledItems());
        assertTrue(result.warnings().stream().noneMatch(w -> w.contains("奇数")));
        verify(jdbcTemplate, times(3)).update(contains("INSERT INTO schedule_participant"),
                any(), eq(1L), eq(112L), any(), any(), anyInt());
    }

    @Test
    void coSchedulesIndependentItemsInSameTimeSlot() {
        loginAs("EVENT_ADMIN");
        Event event = closedEvent();
        event.setStartDate(LocalDate.now().plusDays(1));
        event.setEndDate(event.getStartDate());
        when(eventAccess.lockActive(1L)).thenReturn(event);
        when(jdbcTemplate.queryForObject(contains("status=1"), eq(Long.class), eq(1L))).thenReturn(0L);
        when(scheduleMapper.selectList(any())).thenReturn(List.of());

        SportItem track = item(101L, "男子100米", "TRACK", "TIME", "RANKING");
        SportItem water = item(102L, "男子50米自由泳", "WATER", "TIME", "RANKING");
        SportItem field = item(103L, "男子跳远", "FIELD", "DISTANCE", "RANKING");
        when(sportItemService.list(any(com.baomidou.mybatisplus.core.conditions.Wrapper.class)))
                .thenReturn(List.of(track, water, field));
        when(registrationMapper.selectList(any())).thenReturn(List.of(
                reg(1L, 101L, 201L), reg(2L, 101L, 202L),
                reg(3L, 102L, 203L), reg(4L, 102L, 204L),
                reg(5L, 103L, 205L), reg(6L, 103L, 206L)));
        when(projectCoaches.coaches()).thenReturn(List.of(
                new ProjectCoachAccess.Coach(301L, "张教练", "teacher1", "体育部"),
                new ProjectCoachAccess.Coach(302L, "李教练", "teacher2", "体育学院"),
                new ProjectCoachAccess.Coach(303L, "王教练", "teacher3", "体育学院")));
        doAnswer(inv -> {
            Schedule s = inv.getArgument(0);
            s.setId(s.getSportItemId() * 10);
            return 1;
        }).when(scheduleMapper).insert(any(Schedule.class));

        AutoScheduleDTO dto = new AutoScheduleDTO();
        dto.setEventId(1L);
        AutoScheduleResultVO result = service.autoArrange(dto);

        assertEquals(3, result.schedulesCreated());
        assertEquals(3, result.scheduledItems());
        assertEquals(0, result.matchesCreated());
        ArgumentCaptor<Schedule> captor = ArgumentCaptor.forClass(Schedule.class);
        verify(scheduleMapper, times(3)).insert(captor.capture());
        List<Schedule> created = captor.getAllValues();
        assertEquals(1L, created.stream().map(s -> s.getMatchDate() + " " + s.getStartTime()).distinct().count());
        assertEquals(3L, created.stream().map(Schedule::getLocation).distinct().count());
        assertEquals(3L, created.stream().map(Schedule::getRefereeId).distinct().count());
        assertEquals(LocalTime.of(8, 30), created.get(0).getStartTime());
    }

    @Test
    void doesNotFallbackToOverlappingScheduleWhenAnAthleteIsShared() {
        loginAs("EVENT_ADMIN");
        Event event = closedEvent();
        event.setStartDate(LocalDate.now().plusDays(1));
        event.setEndDate(event.getStartDate());
        when(eventAccess.lockActive(1L)).thenReturn(event);
        when(jdbcTemplate.queryForObject(contains("status=1"), eq(Long.class), eq(1L))).thenReturn(0L);
        when(scheduleMapper.selectList(any())).thenReturn(List.of());

        SportItem first = item(111L, "共享选手-A", "TRACK", "TIME", "RANKING");
        SportItem second = item(112L, "共享选手-B", "TRACK", "TIME", "RANKING");
        when(sportItemService.list(any(com.baomidou.mybatisplus.core.conditions.Wrapper.class)))
                .thenReturn(List.of(first, second));
        when(registrationMapper.selectList(any())).thenReturn(List.of(
                reg(1L, 111L, 201L), reg(2L, 111L, 202L),
                reg(3L, 112L, 201L), reg(4L, 112L, 204L)));
        when(projectCoaches.coaches()).thenReturn(List.of(
                new ProjectCoachAccess.Coach(301L, "张教练", "teacher1", "体育部"),
                new ProjectCoachAccess.Coach(302L, "李教练", "teacher2", "体育学院")));
        doAnswer(inv -> {
            Schedule s = inv.getArgument(0);
            s.setId(s.getSportItemId() * 10);
            return 1;
        }).when(scheduleMapper).insert(any(Schedule.class));

        AutoScheduleDTO dto = new AutoScheduleDTO();
        dto.setEventId(1L);
        dto.setDayStart(LocalTime.of(8, 30));
        dto.setDayEnd(LocalTime.of(9, 20));
        AutoScheduleResultVO result = service.autoArrange(dto);

        assertEquals(1, result.schedulesCreated());
        assertEquals(1, result.scheduledItems());
        assertEquals(1, result.skippedItems().size());
        assertEquals(112L, result.skippedItems().get(0).sportItemId());
        assertTrue(result.skippedItems().get(0).reason().contains("参赛者"));
        verify(scheduleMapper, times(1)).insert(any(Schedule.class));
    }

    @Test
    void createsProperFirstRoundWithByesForFiveKnockoutEntrants() {
        loginAs("EVENT_ADMIN");
        Event event = closedEvent();
        when(eventAccess.lockActive(1L)).thenReturn(event);
        when(jdbcTemplate.queryForObject(contains("status=1"), eq(Long.class), eq(1L))).thenReturn(0L);
        when(scheduleMapper.selectList(any())).thenReturn(List.of());

        SportItem knockout = item(121L, "五人制淘汰赛", "BALL", "WIN_LOSS", "KNOCKOUT");
        when(sportItemService.list(any(com.baomidou.mybatisplus.core.conditions.Wrapper.class)))
                .thenReturn(List.of(knockout));
        when(registrationMapper.selectList(any())).thenReturn(List.of(
                reg(1L, 121L, 201L), reg(2L, 121L, 202L), reg(3L, 121L, 203L),
                reg(4L, 121L, 204L), reg(5L, 121L, 205L)));
        when(projectCoaches.coaches()).thenReturn(List.of(
                new ProjectCoachAccess.Coach(301L, "张教练", "teacher1", "体育部")));
        doAnswer(inv -> {
            Schedule s = inv.getArgument(0);
            s.setId(s.getSportItemId() * 10);
            return 1;
        }).when(scheduleMapper).insert(any(Schedule.class));

        AutoScheduleDTO dto = new AutoScheduleDTO();
        dto.setEventId(1L);
        AutoScheduleResultVO result = service.autoArrange(dto);

        assertEquals(1, result.schedulesCreated());
        assertEquals(1, result.matchesCreated());
        assertEquals(1, result.scheduledItems());
        assertTrue(result.skippedItems().isEmpty());
        assertTrue(result.warnings().stream().anyMatch(w -> w.contains("共 5 人/队") && w.contains("3 人/队轮空")));
        ArgumentCaptor<SportMatch> captor = ArgumentCaptor.forClass(SportMatch.class);
        verify(sportMatchMapper, times(1)).insert(captor.capture());
        assertEquals("1/4决赛", captor.getValue().getRoundName());
        assertNotEquals(captor.getValue().getPlayer1Id(), captor.getValue().getPlayer2Id());
    }

    @Test
    void avoidsAthleteConflictWithAnotherEventsExistingSchedule() {
        loginAs("EVENT_ADMIN");
        Event event = closedEvent();
        event.setStartDate(LocalDate.now().plusDays(1));
        event.setEndDate(event.getStartDate());
        when(eventAccess.lockActive(1L)).thenReturn(event);
        when(jdbcTemplate.queryForObject(contains("status=1"), eq(Long.class), eq(1L))).thenReturn(0L);

        Schedule otherEventSchedule = new Schedule();
        otherEventSchedule.setId(500L);
        otherEventSchedule.setEventId(2L);
        otherEventSchedule.setSportItemId(222L);
        otherEventSchedule.setMatchDate(event.getStartDate());
        otherEventSchedule.setStartTime(LocalTime.of(8, 30));
        otherEventSchedule.setEndTime(LocalTime.of(9, 15));
        otherEventSchedule.setLocation("综合体育馆");
        otherEventSchedule.setStatus(1);
        when(scheduleMapper.selectList(any())).thenReturn(List.of(otherEventSchedule));

        SportItem track = item(131L, "男子100米", "TRACK", "TIME", "RANKING");
        when(sportItemService.list(any(com.baomidou.mybatisplus.core.conditions.Wrapper.class)))
                .thenReturn(List.of(track));
        when(registrationMapper.selectList(any())).thenReturn(
                List.of(reg(1L, 131L, 201L), reg(2L, 131L, 202L)),
                List.of(regInEvent(41L, 2L, 222L, 201L)));
        when(sportMatchMapper.selectList(any())).thenReturn(List.of());
        when(jdbcTemplate.queryForList(contains("registration_member"), any(Object[].class))).thenReturn(List.of());
        when(jdbcTemplate.queryForList(contains("FROM sys_user"), any(Object[].class))).thenReturn(List.of());
        when(jdbcTemplate.queryForList(contains("schedule_participant"), any(Object[].class)))
                .thenReturn(List.of(Map.of("user_id", 201L)));
        when(projectCoaches.coaches()).thenReturn(List.of(
                new ProjectCoachAccess.Coach(301L, "张教练", "teacher1", "体育部"),
                new ProjectCoachAccess.Coach(302L, "李教练", "teacher2", "体育学院") ));
        doAnswer(inv -> {
            Schedule s = inv.getArgument(0);
            s.setId(1310L);
            return 1;
        }).when(scheduleMapper).insert(any(Schedule.class));

        AutoScheduleDTO dto = new AutoScheduleDTO();
        dto.setEventId(1L);
        dto.setOverwriteDrafts(false);
        AutoScheduleResultVO result = service.autoArrange(dto);

        assertEquals(1, result.schedulesCreated());
        assertTrue(result.skippedItems().isEmpty());
        ArgumentCaptor<Schedule> captor = ArgumentCaptor.forClass(Schedule.class);
        verify(scheduleMapper, times(1)).insert(captor.capture());
        assertNotEquals(LocalTime.of(8, 30), captor.getValue().getStartTime());
    }

    private Registration regInEvent(Long id, Long eventId, Long itemId, Long userId) {
        Registration r = reg(id, itemId, userId);
        r.setEventId(eventId);
        return r;
    }

    private SportItem item(Long id, String name, String type, String scoreType, String format) {
        SportItem item = new SportItem();
        item.setId(id);
        item.setEventId(1L);
        item.setName(name);
        item.setType(type);
        item.setScoreType(scoreType);
        item.setSortRule("TIME".equals(scoreType) ? "ASC" : "DESC");
        item.setCompetitionFormat(format);
        item.setStatus(1);
        return item;
    }

    private Registration reg(Long id, Long itemId, Long userId) {
        Registration r = new Registration();
        r.setId(id);
        r.setEventId(1L);
        r.setSportItemId(itemId);
        r.setUserId(userId);
        r.setStatus(2);
        return r;
    }
}
