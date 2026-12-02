package com.sports.modules.event.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.support.SFunction;
import com.sports.common.exception.BusinessException;
import com.sports.common.result.ResultCode;
import com.sports.modules.event.entity.Event;
import com.sports.modules.event.mapper.EventMapper;
import com.sports.security.util.SecurityUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.util.List;
import java.util.Objects;

@Component
@RequiredArgsConstructor
public class EventAccess {
    public static final int DRAFT = 1;
    public static final int REGISTRATION = 2;
    public static final int ONGOING = 3;
    public static final int ENDED = 4;
    public static final int CANCELLED = 5;

    private final EventMapper eventMapper;

    public void restrict(LambdaQueryWrapper<Event> query) {
        if (SecurityUtils.isTeacher()) {
            String department = SecurityUtils.getLoginUser().getDepartment();
            if (StringUtils.hasText(department)) {
                query.eq(Event::getOrganizer, department);
            } else {
                query.eq(Event::getId, -1L);
            }
        } else if (SecurityUtils.isStudent()) {
            query.in(Event::getStatus, REGISTRATION, ONGOING, ENDED);
        }
    }

    public <T> void restrict(LambdaQueryWrapper<T> query, SFunction<T, Long> eventId) {
        if (SecurityUtils.isAdmin()) {
            return;
        }
        LambdaQueryWrapper<Event> events = new LambdaQueryWrapper<Event>().select(Event::getId);
        restrict(events);
        List<Long> visible = eventMapper.selectList(events).stream().map(Event::getId).toList();
        if (visible.isEmpty()) {
            query.eq(eventId, -1L);
        } else {
            query.in(eventId, visible);
        }
    }

    public void requireVisible(Event event) {
        if (event == null) {
            throw new BusinessException(ResultCode.EVENT_NOT_FOUND);
        }
        if (SecurityUtils.isTeacher()) {
            String department = SecurityUtils.getLoginUser().getDepartment();
            if (!StringUtils.hasText(department) || !Objects.equals(department, event.getOrganizer())) {
                throw new BusinessException(ResultCode.FORBIDDEN);
            }
        } else if (SecurityUtils.isStudent()
                && !List.of(REGISTRATION, ONGOING, ENDED).contains(event.getStatus())) {
            throw new BusinessException(ResultCode.FORBIDDEN);
        }
    }

    public Event requireVisible(Long eventId) {
        Event event = eventMapper.selectById(eventId);
        requireVisible(event);
        return event;
    }

    // Keep registration and dependent writes ordered against state changes.
    public Event lock(Long eventId) {
        Event event = eventMapper.selectOne(new LambdaQueryWrapper<Event>()
                .eq(Event::getId, eventId).last("FOR UPDATE"));
        if (event == null) {
            throw new BusinessException(ResultCode.EVENT_NOT_FOUND);
        }
        return event;
    }

    public Event lockActive(Long eventId) {
        Event event = lock(eventId);
        requireVisible(event);
        if (event.getStatus() != REGISTRATION && event.getStatus() != ONGOING) {
            throw new BusinessException("只能操作已发布且未结束的赛事");
        }
        return event;
    }
}
