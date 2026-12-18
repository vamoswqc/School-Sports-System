package com.sports.modules.result;

import com.alibaba.excel.EasyExcel;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sports.common.exception.BusinessException;
import com.sports.common.result.ResultCode;
import com.sports.modules.event.entity.Event;
import com.sports.modules.event.service.EventAccess;
import com.sports.modules.event.service.EventService;
import com.sports.modules.registration.entity.Registration;
import com.sports.modules.registration.mapper.RegistrationMapper;
import com.sports.modules.registration.service.RegistrationRoster;
import com.sports.modules.result.entity.CompetitionResult;
import com.sports.modules.result.mapper.CompetitionResultMapper;
import com.sports.modules.result.service.CompetitionResultService;
import com.sports.modules.result.service.impl.CompetitionResultServiceImpl;
import com.sports.modules.schedule.mapper.ScheduleMapper;
import com.sports.modules.sportitem.entity.SportItem;
import com.sports.modules.sportitem.service.ProjectCoachAccess;
import com.sports.modules.sportitem.service.SportItemService;
import com.sports.modules.system.entity.SysUser;
import com.sports.modules.system.service.SysUserService;
import com.sports.security.domain.LoginUser;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.util.ReflectionTestUtils;

import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ProjectCoachAuthorizationTest {
    @Mock EventService events;
    @Mock RegistrationRoster roster;
    @Mock EventAccess eventAccess;
    @Mock RegistrationMapper registrations;
    @Mock ScheduleMapper schedules;
    @Mock JdbcTemplate jdbc;
    @Mock ObjectMapper objectMapper;
    @Mock SportItemService items;
    @Mock SysUserService users;
    @Mock ProjectCoachAccess projectCoaches;
    @Mock CompetitionResultMapper mapper;
    @InjectMocks CompetitionResultServiceImpl service;

    private Event event;

    @BeforeAll
    static void initMybatisLambdaCache() {
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ""), CompetitionResult.class);
    }

    @BeforeEach
    void setup() {
        ReflectionTestUtils.setField(service, "baseMapper", mapper);
        event = new Event();
        event.setId(10L);
        event.setName("春季田径运动会");
        event.setStatus(EventAccess.ONGOING);
        lenient().when(eventAccess.lock(10L)).thenReturn(event);
    }

    @AfterEach
    void clearSecurity() {
        SecurityContextHolder.clearContext();
    }

    private void loginTeacher(Long userId) {
        LoginUser loginUser = new LoginUser();
        loginUser.setUserId(userId);
        loginUser.setUsername("teacher" + userId);
        loginUser.setRole("TEACHER");
        loginUser.setStatus(1);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(loginUser, null, loginUser.getAuthorities()));
    }

    @Test
    void unassignedCoachCannotCreateResultEvenInAVisibleEvent() {
        SportItem item = new SportItem();
        item.setId(20L);
        item.setEventId(10L);
        when(items.getById(20L)).thenReturn(item);
        doThrow(new BusinessException(ResultCode.FORBIDDEN)).when(projectCoaches).requireAssigned(20L);
        CompetitionResult input = result();
        input.setScore(BigDecimal.TEN);
        assertEquals(403, assertThrows(BusinessException.class, () -> service.saveResult(input)).getCode());
        verifyNoInteractions(registrations, mapper);
    }

    @Test
    void reassignedCoachCannotEditExistingResultsRegardlessOfOriginalRecorder() {
        CompetitionResult old = result();
        old.setId(30L);
        old.setRecorderId(99L);
        when(mapper.selectById(30L)).thenReturn(old);
        doThrow(new BusinessException(ResultCode.FORBIDDEN)).when(projectCoaches).requireAssigned(20L);
        CompetitionResult input = result();
        input.setId(30L);
        assertEquals(403, assertThrows(BusinessException.class, () -> service.updateResult(input)).getCode());
        verify(mapper, never()).updateById(any());
        verifyNoInteractions(registrations);
    }

    @Test
    void unassignedCoachCannotPublishProjectResults() {
        loginTeacher(301L);
        SportItem item = new SportItem();
        item.setId(20L);
        item.setEventId(10L);
        when(items.getById(20L)).thenReturn(item);
        doThrow(new BusinessException(ResultCode.FORBIDDEN)).when(projectCoaches).requireAssigned(20L);

        assertEquals(403, assertThrows(BusinessException.class,
                () -> service.changeProjectPublication(10L, 20L, true)).getCode());
    }

    @Test
    void buildImportTemplateGeneratesProjectSpecificColumnsAndPreFillsRoster() {
        SportItem timeItem = new SportItem();
        timeItem.setId(20L);
        timeItem.setEventId(10L);
        timeItem.setName("男子800米");
        timeItem.setScoreType("TIME");
        timeItem.setScoreUnit("秒");
        timeItem.setParticipationMode("INDIVIDUAL");
        when(items.getById(20L)).thenReturn(timeItem);
        when(events.getById(10L)).thenReturn(event);
        when(projectCoaches.participants(20L)).thenReturn(List.of(
                new ProjectCoachAccess.Participant(40L, "张三", "2024001", null)));
        when(mapper.selectList(any())).thenReturn(List.of());

        CompetitionResultService.ImportTemplate timeTpl = service.buildImportTemplate(10L, 20L);
        assertTrue(timeTpl.fileName().contains("男子800米"));
        assertEquals(List.of("学号"), timeTpl.head().get(0));
        assertEquals(List.of("用时（秒）"), timeTpl.head().get(2));
        assertEquals(1, timeTpl.rows().size());
        assertEquals("2024001", timeTpl.rows().get(0).get(0));

        SportItem teamItem = new SportItem();
        teamItem.setId(21L);
        teamItem.setEventId(10L);
        teamItem.setName("三人篮球");
        teamItem.setScoreType("WIN_LOSS");
        teamItem.setScoreUnit("分");
        teamItem.setParticipationMode("TEAM");
        when(items.getById(21L)).thenReturn(teamItem);
        when(projectCoaches.participants(21L)).thenReturn(List.of(
                new ProjectCoachAccess.Participant(41L, "李四", "2024002", "计算机一队")));

        CompetitionResultService.ImportTemplate teamTpl = service.buildImportTemplate(10L, 21L);
        assertEquals(List.of("队伍名称"), teamTpl.head().get(0));
        assertEquals(List.of("胜负（胜/负）"), teamTpl.head().get(3));
        assertEquals("计算机一队", teamTpl.rows().get(0).get(0));
    }

    @Test
    void importProjectResultsParsesTimeAndWinLossFormatsSafely() throws Exception {
        loginTeacher(301L);

        SportItem timeItem = new SportItem();
        timeItem.setId(20L);
        timeItem.setEventId(10L);
        timeItem.setName("男子800米");
        timeItem.setScoreType("TIME");
        timeItem.setScoreUnit("秒");
        timeItem.setParticipationMode("INDIVIDUAL");
        when(items.getById(20L)).thenReturn(timeItem);

        Registration reg1 = new Registration();
        reg1.setId(101L);
        reg1.setEventId(10L);
        reg1.setSportItemId(20L);
        reg1.setUserId(40L);
        reg1.setStatus(2);
        Registration reg2 = new Registration();
        reg2.setId(102L);
        reg2.setEventId(10L);
        reg2.setSportItemId(20L);
        reg2.setUserId(41L);
        reg2.setStatus(2);
        when(registrations.selectList(any())).thenReturn(List.of(reg1, reg2));

        SysUser u1 = new SysUser();
        u1.setId(40L);
        u1.setStudentNo("2024001");
        SysUser u2 = new SysUser();
        u2.setId(41L);
        u2.setStudentNo("2024002");
        when(users.listByIds(anyCollection())).thenReturn(List.of(u1, u2));
        when(mapper.selectList(any())).thenReturn(List.of());
        when(mapper.insert(any())).thenReturn(1);
        when(mapper.update(any(), any())).thenReturn(1);

        ByteArrayOutputStream out = new ByteArrayOutputStream();
        EasyExcel.write(out)
                .head(List.of(List.of("学号"), List.of("姓名"), List.of("用时（秒）"),
                        List.of("成绩状态（正常/DNS/DNF/DSQ）"), List.of("成绩说明"), List.of("积分"), List.of("备注")))
                .sheet("成绩导入")
                .doWrite(List.of(
                        List.of("2024001", "张三", "1:25.30", "", "", "7", ""),
                        List.of("2024002", "李四", "", "", "", "", ""),
                        List.of("2024999", "未知", "12.50", "", "", "", "")));

        MockMultipartFile file = new MockMultipartFile("file", "scores.xlsx",
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", out.toByteArray());

        Map<String, Object> summary = service.importResults(10L, 20L, file);
        assertEquals(1, summary.get("created"));
        assertEquals(1, summary.get("skipped"));
        assertEquals(1, summary.get("fail"));
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> errors = (List<Map<String, Object>>) summary.get("errors");
        assertEquals(1, errors.size());

        ArgumentCaptor<CompetitionResult> savedCaptor = ArgumentCaptor.forClass(CompetitionResult.class);
        verify(mapper).insert(savedCaptor.capture());
        CompetitionResult saved = savedCaptor.getValue();
        assertEquals(0, new BigDecimal("85.30").compareTo(saved.getScore()));
        assertEquals("1:25.30", saved.getScoreText());
        assertEquals("NORMAL", saved.getResultStatus());
        assertEquals(7, saved.getPoints());
        assertFalse(Boolean.TRUE.equals(saved.getPublished()));
    }

    private void loginOrganizer(Long userId) {
        LoginUser loginUser = new LoginUser();
        loginUser.setUserId(userId);
        loginUser.setUsername("organizer" + userId);
        loginUser.setRole("EVENT_ADMIN");
        loginUser.setStatus(1);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(loginUser, null, loginUser.getAuthorities()));
    }

    @Test
    void projectCoachCanDeleteUnpublishedResultButNotPublishedResult() {
        loginTeacher(301L);
        CompetitionResult draft = result();
        draft.setId(31L);
        draft.setPublished(false);
        when(mapper.selectById(31L)).thenReturn(draft);
        when(mapper.selectOne(any(), anyBoolean())).thenReturn(draft);

        assertDoesNotThrow(() -> service.deleteResult(31L));
        verify(mapper).deleteById(argThat((CompetitionResult r) -> Long.valueOf(31L).equals(r.getId())));

        CompetitionResult published = result();
        published.setId(32L);
        published.setPublished(true);
        when(mapper.selectById(32L)).thenReturn(published);
        when(mapper.selectOne(any(), anyBoolean())).thenReturn(published);

        BusinessException ex = assertThrows(BusinessException.class, () -> service.deleteResult(32L));
        assertTrue(ex.getMessage().contains("撤回发布"));
    }

    @Test
    void eventOrganizerCanWithdrawPublicationButCannotPublish() {
        loginOrganizer(201L);
        assertEquals(403, assertThrows(BusinessException.class,
                () -> service.changeProjectPublication(10L, 20L, true)).getCode());

        SportItem item = new SportItem();
        item.setId(20L);
        item.setEventId(10L);
        when(items.getById(20L)).thenReturn(item);
        CompetitionResult existing = result();
        existing.setId(33L);
        existing.setPublished(true);
        when(mapper.selectOne(any(), anyBoolean())).thenReturn(existing);

        assertDoesNotThrow(() -> service.changeProjectPublication(10L, 20L, false));
    }

    @Test
    void pageResultsScopesTeachersToManagedOrHistoricalProjects() {
        loginTeacher(301L);
        when(projectCoaches.managedOrHistoricalProjectIds(301L)).thenReturn(List.of());
        var emptyPage = service.pageResults(1, 10, null, null, null, null);
        assertEquals(0L, emptyPage.getTotal());
        assertTrue(emptyPage.getRecords().isEmpty());
        verify(mapper, never()).selectPage(any(), any());

        when(projectCoaches.managedOrHistoricalProjectIds(301L)).thenReturn(List.of(20L, 21L));
        when(mapper.selectPage(any(), any())).thenReturn(new com.baomidou.mybatisplus.extension.plugins.pagination.Page<>());
        service.pageResults(1, 10, null, null, null, null);
        verify(mapper, times(1)).selectPage(any(), any());

        loginOrganizer(201L);
        service.pageResults(1, 10, null, null, null, null);
        verify(mapper, times(2)).selectPage(any(), any());
        verify(projectCoaches, times(2)).managedOrHistoricalProjectIds(301L);
        verify(projectCoaches, never()).managedOrHistoricalProjectIds(201L);
    }

    private CompetitionResult result() {
        CompetitionResult result = new CompetitionResult();
        result.setEventId(10L);
        result.setSportItemId(20L);
        result.setUserId(40L);
        return result;
    }
}
