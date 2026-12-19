package com.sports.modules.sportitem.controller;

import com.sports.common.exception.BusinessException;
import com.sports.modules.event.entity.Event;
import com.sports.modules.event.service.EventAccess;
import com.sports.modules.sportitem.entity.SportItem;
import com.sports.modules.sportitem.service.ProjectCoachAccess;
import com.sports.modules.sportitem.service.SportItemService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.JdbcTemplate;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SportItemFormatValidationTest {

    @Mock SportItemService sportItemService;
    @Mock EventAccess eventAccess;
    @Mock JdbcTemplate jdbcTemplate;
    @Mock ProjectCoachAccess projectCoaches;

    private SportItemController controller;

    @BeforeEach
    void setup() {
        controller = new SportItemController(sportItemService, eventAccess, jdbcTemplate, projectCoaches);
    }

    @Test
    void rejectsTimedKnockout() {
        when(eventAccess.lock(1L)).thenReturn(editableEvent());

        BusinessException error = assertThrows(BusinessException.class,
                () -> controller.create(item("TIME", "KNOCKOUT")));

        assertTrue(error.getMessage().contains("胜负"));
        verify(sportItemService, never()).save(any());
    }

    @Test
    void rejectsWinLossForRankingOrMultiParty() {
        when(eventAccess.lock(1L)).thenReturn(editableEvent());

        assertTrue(assertThrows(BusinessException.class,
                () -> controller.create(item("WIN_LOSS", "RANKING"))).getMessage().contains("仅适用于"));
        assertTrue(assertThrows(BusinessException.class,
                () -> controller.create(item("WIN_LOSS", "MULTI_PARTY"))).getMessage().contains("仅适用于"));
        verify(sportItemService, never()).save(any());
    }

    @Test
    void acceptsCompatibleFormatAndScoreTypePairs() {
        when(eventAccess.lock(1L)).thenReturn(editableEvent());

        assertDoesNotThrow(() -> controller.create(item("TIME", "RANKING")));
        assertDoesNotThrow(() -> controller.create(item("DISTANCE", "MULTI_PARTY")));
        assertDoesNotThrow(() -> controller.create(item("WIN_LOSS", "KNOCKOUT")));
        assertDoesNotThrow(() -> controller.create(item("WIN_LOSS", "ROUND_ROBIN")));
        verify(sportItemService, org.mockito.Mockito.times(4)).save(any());
    }

    @Test
    void keepsLegacyRowsWithoutExplicitFormatEditable() {
        when(eventAccess.lock(1L)).thenReturn(editableEvent());

        assertDoesNotThrow(() -> controller.create(item("WIN_LOSS", null)));
    }

    @Test
    void revalidatesAfterRestoringExistingFormatOnUpdate() {
        SportItem existing = item("WIN_LOSS", "ROUND_ROBIN");
        existing.setId(55L);
        when(sportItemService.getById(55L)).thenReturn(existing);
        when(eventAccess.lock(1L)).thenReturn(editableEvent());
        when(sportItemService.getOne(any())).thenReturn(existing);

        SportItem patch = item("TIME", null);
        patch.setId(55L);
        BusinessException error = assertThrows(BusinessException.class, () -> controller.update(55L, patch));

        assertTrue(error.getMessage().contains("胜负"));
        verify(sportItemService, never()).updateById(any());
    }

    private Event editableEvent() {
        Event event = new Event();
        event.setId(1L);
        event.setStatus(EventAccess.REGISTRATION);
        return event;
    }

    private SportItem item(String scoreType, String format) {
        SportItem item = new SportItem();
        item.setEventId(1L);
        item.setName("兼容性测试项目");
        item.setType("TRACK");
        item.setScoreType(scoreType);
        item.setSortRule("TIME".equals(scoreType) ? "ASC" : "DESC");
        item.setCompetitionFormat(format);
        item.setMaxParticipants(100);
        item.setMaxPerCollege(0);
        item.setParticipationMode("INDIVIDUAL");
        item.setGenderLimit(0);
        return item;
    }
}
