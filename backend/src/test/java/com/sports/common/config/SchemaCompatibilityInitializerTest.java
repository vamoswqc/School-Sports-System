package com.sports.common.config;

import com.alibaba.druid.wall.WallCheckResult;
import com.alibaba.druid.wall.WallConfig;
import com.alibaba.druid.wall.spi.MySqlWallProvider;
import com.sports.modules.sportitem.service.ProjectCoachAccess;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class SchemaCompatibilityInitializerTest {

    @Test
    void allExecutedSqlPassesDruidDefaultWallFilter() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        when(jdbc.queryForList(anyString())).thenReturn(List.of());
        when(jdbc.queryForList(anyString(), eq(Long.class))).thenReturn(List.of(5L));
        when(jdbc.update(anyString(), (Object) any())).thenReturn(1);

        SchemaCompatibilityInitializer initializer = new SchemaCompatibilityInitializer(jdbc);
        initializer.ensureSchema();

        ArgumentCaptor<String> showCaptor = ArgumentCaptor.forClass(String.class);
        verify(jdbc, times(5)).queryForList(showCaptor.capture());

        ArgumentCaptor<String> ddlCaptor = ArgumentCaptor.forClass(String.class);
        verify(jdbc, times(5)).execute(ddlCaptor.capture());

        ArgumentCaptor<String> selectCaptor = ArgumentCaptor.forClass(String.class);
        verify(jdbc).queryForList(selectCaptor.capture(), eq(Long.class));

        ArgumentCaptor<String> updateCaptor = ArgumentCaptor.forClass(String.class);
        verify(jdbc).update(updateCaptor.capture(), eq(5L));

        MySqlWallProvider wallProvider = new MySqlWallProvider(new WallConfig());
        for (String sql : showCaptor.getAllValues()) {
            assertPassesWall(wallProvider, sql);
        }
        for (String sql : ddlCaptor.getAllValues()) {
            assertPassesWall(wallProvider, sql);
        }
        for (String sql : selectCaptor.getAllValues()) {
            assertPassesWall(wallProvider, sql);
        }
        for (String sql : updateCaptor.getAllValues()) {
            assertPassesWall(wallProvider, sql);
        }

        // Verify ProjectCoachAccess.assignedProjects SQL is also compatible with Druid WallFilter
        JdbcTemplate projectJdbc = mock(JdbcTemplate.class);
        new ProjectCoachAccess(projectJdbc).assignedProjects(1L);
        ArgumentCaptor<String> assignedSqlCaptor = ArgumentCaptor.forClass(String.class);
        verify(projectJdbc).query(assignedSqlCaptor.capture(), any(RowMapper.class), eq(1L));
        assertPassesWall(wallProvider, assignedSqlCaptor.getValue());
    }

    @Test
    void skipsDdlWhenColumnsAndTableAlreadyExist() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        when(jdbc.queryForList(anyString())).thenReturn(List.of(Map.of("ok", 1)));
        when(jdbc.queryForList(anyString(), eq(Long.class))).thenReturn(List.of());

        SchemaCompatibilityInitializer initializer = new SchemaCompatibilityInitializer(jdbc);
        initializer.ensureSchema();

        verify(jdbc, never()).execute(anyString());
        verify(jdbc, never()).update(anyString(), (Object[]) any());
    }

    private void assertPassesWall(MySqlWallProvider wallProvider, String sql) {
        WallCheckResult result = wallProvider.check(sql);
        assertTrue(result.getViolations().isEmpty(),
                () -> "Druid WallFilter rejected SQL [" + sql + "] with violations: " + result.getViolations());
    }
}
