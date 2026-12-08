package com.sports.modules.result;

import com.sports.common.exception.BusinessException;
import com.sports.common.result.ResultCode;
import com.sports.modules.event.entity.Event;
import com.sports.modules.event.service.EventAccess;
import com.sports.modules.event.service.EventService;
import com.sports.modules.registration.mapper.RegistrationMapper;
import com.sports.modules.result.entity.CompetitionResult;
import com.sports.modules.result.mapper.CompetitionResultMapper;
import com.sports.modules.result.service.impl.CompetitionResultServiceImpl;
import com.sports.modules.sportitem.entity.SportItem;
import com.sports.modules.sportitem.service.ProjectCoachAccess;
import com.sports.modules.sportitem.service.SportItemService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ProjectCoachAuthorizationTest {
    @Mock EventService events;
    @Mock EventAccess eventAccess;
    @Mock RegistrationMapper registrations;
    @Mock SportItemService items;
    @Mock ProjectCoachAccess projectCoaches;
    @Mock CompetitionResultMapper mapper;
    @InjectMocks CompetitionResultServiceImpl service;

    @BeforeEach
    void setup() {
        ReflectionTestUtils.setField(service, "baseMapper", mapper);
        Event event = new Event();
        event.setId(10L);
        event.setStatus(EventAccess.ONGOING);
        when(eventAccess.lock(10L)).thenReturn(event);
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

    private CompetitionResult result() {
        CompetitionResult result = new CompetitionResult();
        result.setEventId(10L);
        result.setSportItemId(20L);
        result.setUserId(40L);
        return result;
    }
}
