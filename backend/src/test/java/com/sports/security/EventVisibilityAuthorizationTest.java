package com.sports.security;

import com.sports.common.exception.BusinessException;
import com.sports.common.result.ResultCode;
import com.sports.modules.event.entity.Event;
import com.sports.modules.event.mapper.EventMapper;
import com.sports.modules.event.service.EventAccess;
import com.sports.modules.sportitem.controller.SportItemController;
import com.sports.modules.sportitem.entity.SportItem;
import com.sports.modules.sportitem.service.ProjectCoachAccess;
import com.sports.modules.sportitem.service.SportItemService;
import com.sports.modules.system.service.CollegeDirectory;
import com.sports.security.domain.LoginUser;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class EventVisibilityAuthorizationTest {

    @Mock EventMapper eventMapper;
    @Mock CollegeDirectory colleges;
    @Mock ProjectCoachAccess projectCoaches;
    @Mock SportItemService sportItemService;
    @Mock JdbcTemplate jdbcTemplate;

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    private void authenticate(String role) {
        LoginUser user = new LoginUser();
        user.setUserId(10L);
        user.setUsername(role.toLowerCase());
        user.setRole(role);
        user.setStatus(1);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(user, null, user.getAuthorities()));
    }

    private Event eventWithStatus(int status) {
        Event event = new Event();
        event.setId(1L);
        event.setStatus(status);
        return event;
    }

    @ParameterizedTest
    @ValueSource(strings = {"ADMIN", "EVENT_ADMIN"})
    void adminsCanViewDraftAndCancelledEvents(String role) {
        authenticate(role);
        EventAccess access = new EventAccess(eventMapper, colleges, projectCoaches);

        assertDoesNotThrow(() -> access.requireVisible(eventWithStatus(EventAccess.DRAFT)));
        assertDoesNotThrow(() -> access.requireVisible(eventWithStatus(EventAccess.CANCELLED)));
        assertDoesNotThrow(() -> access.requireVisible(eventWithStatus(EventAccess.REGISTRATION)));
    }

    @ParameterizedTest
    @ValueSource(strings = {"TEACHER", "STUDENT"})
    void teachersAndStudentsCannotViewDraftOrCancelledEvents(String role) {
        authenticate(role);
        EventAccess access = new EventAccess(eventMapper, colleges, projectCoaches);

        BusinessException draftEx = assertThrows(BusinessException.class,
                () -> access.requireVisible(eventWithStatus(EventAccess.DRAFT)));
        assertEquals(ResultCode.FORBIDDEN.getCode(), draftEx.getCode());

        BusinessException cancelledEx = assertThrows(BusinessException.class,
                () -> access.requireVisible(eventWithStatus(EventAccess.CANCELLED)));
        assertEquals(ResultCode.FORBIDDEN.getCode(), cancelledEx.getCode());

        assertDoesNotThrow(() -> access.requireVisible(eventWithStatus(EventAccess.REGISTRATION)));
        assertDoesNotThrow(() -> access.requireVisible(eventWithStatus(EventAccess.ONGOING)));
        assertDoesNotThrow(() -> access.requireVisible(eventWithStatus(EventAccess.ENDED)));
    }

    @Test
    void inactiveSportItemHiddenFromTeachersAndStudents() {
        EventAccess access = new EventAccess(eventMapper, colleges, projectCoaches);
        SportItemController controller = new SportItemController(
                sportItemService, access, jdbcTemplate, projectCoaches);

        SportItem inactive = new SportItem();
        inactive.setId(99L);
        inactive.setEventId(1L);
        inactive.setStatus(0);
        when(sportItemService.getById(99L)).thenReturn(inactive);
        when(eventMapper.selectById(1L)).thenReturn(eventWithStatus(EventAccess.REGISTRATION));

        for (String role : new String[]{"TEACHER", "STUDENT"}) {
            authenticate(role);
            BusinessException ex = assertThrows(BusinessException.class, () -> controller.getById(99L));
            assertEquals(ResultCode.NOT_FOUND.getCode(), ex.getCode());
        }

        for (String role : new String[]{"ADMIN", "EVENT_ADMIN"}) {
            authenticate(role);
            assertDoesNotThrow(() -> controller.getById(99L));
        }
    }
}
