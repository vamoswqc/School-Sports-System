package com.sports.modules.sportitem.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.sports.modules.sportitem.entity.SportItem;
import com.sports.modules.event.service.EventAccess;
import com.sports.modules.event.entity.Event;
import com.sports.modules.registration.service.CollegeQuota;
import com.sports.security.util.SecurityUtils;
import lombok.RequiredArgsConstructor;
import com.sports.modules.sportitem.mapper.SportItemMapper;
import com.sports.modules.sportitem.service.SportItemService;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.List;
import java.util.Map;

/**
 * 运动项目 Service 实现
 *
 * @author sports
 */
@Service
@RequiredArgsConstructor
public class SportItemServiceImpl extends ServiceImpl<SportItemMapper, SportItem> implements SportItemService {

    private final EventAccess eventAccess;
    private final CollegeQuota collegeQuota;
    private final com.sports.modules.sportitem.service.ProjectCoachAccess projectCoaches;

    @Override
    public List<SportItem> getByEventId(Long eventId, boolean includeInactive) {
        LambdaQueryWrapper<SportItem> wrapper = new LambdaQueryWrapper<>();
        Event event = eventAccess.requireVisible(eventId);
        wrapper.eq(SportItem::getEventId, eventId)
                .eq(!includeInactive || SecurityUtils.isStudent(), SportItem::getStatus, 1)
                .orderByAsc(SportItem::getId);
        List<SportItem> items = this.list(wrapper);
        if (SecurityUtils.isStudent() && EventAccess.COLLEGE.equals(event.getParticipationScope())
                && items.stream().anyMatch(item -> item.getMaxPerCollege() != null && item.getMaxPerCollege() > 0)) {
            Long collegeId = SecurityUtils.getLoginUser().getCollegeId();
            Map<Long, Integer> usage = collegeId == null ? Map.of() : collegeQuota.usedByItem(eventId, collegeId);
            items.stream().filter(item -> item.getMaxPerCollege() != null && item.getMaxPerCollege() > 0)
                    .forEach(item -> item.setCollegeRemaining(Math.max(0, item.getMaxPerCollege() - usage.getOrDefault(item.getId(), 0))));
        }
        fillCoachNames(items);
        return items;
    }

    @Override
    public IPage<SportItem> pageItems(Integer current, Integer size, Long eventId, String type, Integer status, String name) {
        Page<SportItem> page = new Page<>(current, size);

        LambdaQueryWrapper<SportItem> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(eventId != null, SportItem::getEventId, eventId)
                .eq(StringUtils.hasText(type), SportItem::getType, type)
                .eq(status != null, SportItem::getStatus, status)
                .like(StringUtils.hasText(name), SportItem::getName, name)
                .orderByDesc(SportItem::getCreateTime);

        eventAccess.restrict(wrapper, SportItem::getEventId);
        wrapper.eq(SecurityUtils.isStudent(), SportItem::getStatus, 1).orderByDesc(SportItem::getId);
        IPage<SportItem> result = this.page(page, wrapper);
        fillCoachNames(result.getRecords());
        return result;
    }

    private void fillCoachNames(List<SportItem> items) {
        if (items == null || items.isEmpty()) return;
        Map<Long, String> names = projectCoaches.coachNames(items.stream()
                .map(SportItem::getResponsibleCoachId).toList());
        items.forEach(item -> {
            if (item.getResponsibleCoachId() != null) {
                item.setResponsibleCoachName(names.getOrDefault(item.getResponsibleCoachId(), "教师账号已移除"));
            }
        });
    }
}
