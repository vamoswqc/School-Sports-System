package com.sports.modules.match.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.sports.common.exception.BusinessException;
import com.sports.common.result.ResultCode;
import com.sports.modules.event.entity.Event;
import com.sports.modules.event.service.EventService;
import com.sports.modules.event.service.EventAccess;
import com.sports.modules.registration.entity.Registration;
import com.sports.modules.registration.mapper.RegistrationMapper;
import com.sports.modules.schedule.entity.Schedule;
import com.sports.modules.schedule.mapper.ScheduleMapper;
import java.util.ArrayList;
import java.time.LocalDate;
import java.util.Collections;
import com.sports.modules.match.entity.SportMatch;
import com.sports.modules.match.mapper.SportMatchMapper;
import com.sports.modules.match.service.SportMatchService;
import com.sports.modules.match.vo.SportMatchVO;
import com.sports.modules.sportitem.entity.SportItem;
import com.sports.modules.sportitem.service.SportItemService;
import com.sports.modules.system.entity.SysUser;
import com.sports.modules.system.service.SysUserService;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.BeanUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 对阵 Service 实现
 *
 * @author sports
 */
@Service
@RequiredArgsConstructor
public class SportMatchServiceImpl extends ServiceImpl<SportMatchMapper, SportMatch> implements SportMatchService {

    private final EventService eventService;
    private final com.sports.modules.registration.service.RegistrationRoster roster;
    private final EventAccess eventAccess;
    private final ScheduleMapper scheduleMapper;
    private final RegistrationMapper registrationMapper;
    private final SportItemService sportItemService;
    private final SysUserService sysUserService;

    @Override
    public IPage<SportMatchVO> pageMatches(Integer current, Integer size, Long eventId,
                                           Long sportItemId, Integer status) {
        Page<SportMatch> page = new Page<>(current, size);
        LambdaQueryWrapper<SportMatch> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(eventId != null, SportMatch::getEventId, eventId)
                .eq(sportItemId != null, SportMatch::getSportItemId, sportItemId)
                .eq(status != null, SportMatch::getStatus, status)
                .orderByAsc(SportMatch::getMatchTime)
                .orderByAsc(SportMatch::getId);
        eventAccess.restrictCompetition(wrapper, SportMatch::getEventId);
        IPage<SportMatch> matchPage = this.page(page, wrapper);

        List<SportMatchVO> voList = convertToVOList(matchPage.getRecords());
        Page<SportMatchVO> voPage = new Page<>(matchPage.getCurrent(), matchPage.getSize(), matchPage.getTotal());
        voPage.setRecords(voList);
        return voPage;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void saveMatch(SportMatch match) {
        Event event = eventAccess.lockActive(match.getEventId());
        eventAccess.requireCompetitionOperator(event);
        match.setId(null);
        validate(match, null);
        requireRosterReady(event, match.getSportItemId(), match.getRoundNo());
        fillWinner(match);
        this.save(match);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateMatch(SportMatch match) {
        SportMatch existing = lockMatch(match.getId());
        if (!Objects.equals(match.getEventId(), existing.getEventId())
                || !Objects.equals(match.getSportItemId(), existing.getSportItemId())
                || (existing.getScheduleId() != null && !Objects.equals(match.getScheduleId(), existing.getScheduleId()))) {
            throw new BusinessException("不能更换已有对阵的赛事、项目或已绑定的赛程");
        }
        validate(match, existing);
        fillWinner(match);
        requireUnchangedWinnerIfAdvanced(existing, match.getWinnerId());
        this.updateById(match);
    }

    private void requireUnchangedWinnerIfAdvanced(SportMatch existing, Long winnerId) {
        if (Objects.equals(existing.getWinnerId(), winnerId) || existing.getRoundNo() == null) {
            return;
        }
        // 持有赛事锁后读取最新对阵，避免与下一轮抽签交错时漏判。
        SportMatch laterMatch = this.getOne(new LambdaQueryWrapper<SportMatch>()
                .select(SportMatch::getId)
                .eq(SportMatch::getEventId, existing.getEventId())
                .eq(SportMatch::getSportItemId, existing.getSportItemId())
                .gt(SportMatch::getRoundNo, existing.getRoundNo())
                .ne(SportMatch::getStatus, 4)
                .last("LIMIT 1 FOR UPDATE"));
        if (laterMatch != null) {
            throw new BusinessException("该项目已编排后续轮次，不能更换本场胜者或改为平局");
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteMatch(Long id) {
        if (!Integer.valueOf(1).equals(lockMatch(id).getStatus())) {
            throw new BusinessException("只能删除未开始的对阵");
        }
        this.removeById(id);
    }

    private SportMatch lockMatch(Long id) {
        SportMatch old = this.getById(id);
        if (old == null) {
            throw new BusinessException(ResultCode.NOT_FOUND);
        }
        eventAccess.requireCompetitionOperator(eventAccess.lockActive(old.getEventId()));
        SportMatch match = this.getOne(new LambdaQueryWrapper<SportMatch>()
                .eq(SportMatch::getId, id).last("FOR UPDATE"));
        if (match == null || Integer.valueOf(4).equals(match.getStatus())) {
            throw new BusinessException("该对阵已失效");
        }
        return match;
    }

    private Schedule requireSchedule(Long id) {
        Schedule schedule = id == null ? null : scheduleMapper.selectById(id);
        if (schedule == null || Integer.valueOf(4).equals(schedule.getStatus())) {
            throw new BusinessException("请选择有效赛程");
        }
        return schedule;
    }

    private void validate(SportMatch match, SportMatch existing) {
        Schedule schedule = requireSchedule(match.getScheduleId());
        SportItem item = sportItemService.getById(match.getSportItemId());
        if (!Objects.equals(schedule.getEventId(), match.getEventId())
                || !Objects.equals(schedule.getSportItemId(), match.getSportItemId())
                || item == null || (!"BALL".equals(item.getType()) && !"WIN_LOSS".equals(item.getScoreType()))) {
            throw new BusinessException("所选赛程必须属于该赛事和对抗项目");
        }
        List<Long> players = approvedPlayers(match.getEventId(), match.getSportItemId());
        if (match.getPlayer1Id() == null || match.getPlayer2Id() == null
                || Objects.equals(match.getPlayer1Id(), match.getPlayer2Id())
                || !players.contains(match.getPlayer1Id()) || !players.contains(match.getPlayer2Id())) {
            throw new BusinessException("请选择两位不同且已通过审核的选手");
        }
        if (schedule.getStatus() != 1 && (existing == null
                || !Objects.equals(existing.getPlayer1Id(), match.getPlayer1Id())
                || !Objects.equals(existing.getPlayer2Id(), match.getPlayer2Id()))) {
            throw new BusinessException("赛程开始后不能新增对阵或更换选手");
        }
        List<Long> pair = List.of(match.getPlayer1Id(), match.getPlayer2Id());
        if (this.count(new LambdaQueryWrapper<SportMatch>().eq(SportMatch::getScheduleId, schedule.getId())
                .ne(match.getId() != null, SportMatch::getId, match.getId())
                .and(query -> query.in(SportMatch::getPlayer1Id, pair).or().in(SportMatch::getPlayer2Id, pair))) > 0) {
            throw new BusinessException("该赛程已有这两位选手中的一位参赛");
        }
        Integer first = match.getScore1();
        Integer second = match.getScore2();
        if ((first == null) != (second == null) || (first != null && (first < 0 || second < 0))) {
            throw new BusinessException("请同时填写双方的有效比分");
        }
        if (first != null && schedule.getStatus() == 1) {
            throw new BusinessException("请先开始赛程再录入比分");
        }
        if (first == null && existing != null && Integer.valueOf(3).equals(existing.getStatus())) {
            throw new BusinessException("已结束对阵必须保留比分");
        }
        applySchedule(match, schedule);
    }

    private void applySchedule(SportMatch match, Schedule schedule) {
        match.setRoundName(schedule.getScheduleName());
        match.setGroupNo(schedule.getGroupNo());
        match.setRoundNo(schedule.getRoundNo());
        match.setMatchTime(schedule.getMatchDate().atTime(schedule.getStartTime()));
        match.setLocation(schedule.getLocation());
        match.setStatus(schedule.getStatus() == 1 ? 1 : 2);
        match.setWinnerId(null);
    }

    private List<Long> approvedPlayers(Long eventId, Long itemId) {
        return registrationMapper.selectList(new LambdaQueryWrapper<Registration>()
                .eq(Registration::getEventId, eventId).eq(Registration::getSportItemId, itemId)
                .eq(Registration::getStatus, 2)).stream().map(Registration::getUserId).toList();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public int generateMatches(Long scheduleId) {
        Schedule initial = requireSchedule(scheduleId);
        Event event = eventAccess.lockActive(initial.getEventId());
        eventAccess.requireCompetitionOperator(event);
        Schedule schedule = requireSchedule(scheduleId);
        SportItem item = sportItemService.getById(schedule.getSportItemId());
        if (item == null || (!"BALL".equals(item.getType()) && !"WIN_LOSS".equals(item.getScoreType())) || schedule.getStatus() != 1
                || this.count(new LambdaQueryWrapper<SportMatch>().eq(SportMatch::getScheduleId, scheduleId)) > 0) {
            throw new BusinessException("只能对尚无对阵的未开始对抗项目赛程抽签");
        }
        requireRosterReady(event, schedule.getSportItemId(), schedule.getRoundNo());
        List<Long> players = new ArrayList<>(approvedPlayers(schedule.getEventId(), schedule.getSportItemId()));
        if (schedule.getRoundNo() != null && schedule.getRoundNo() > 1) {
            List<SportMatch> previous = this.list(new LambdaQueryWrapper<SportMatch>()
                    .eq(SportMatch::getEventId, schedule.getEventId())
                    .eq(SportMatch::getSportItemId, schedule.getSportItemId())
                    .eq(SportMatch::getRoundNo, schedule.getRoundNo() - 1)
                    .last("FOR UPDATE"));
            if (previous.isEmpty() || previous.stream().anyMatch(match -> match.getStatus() != 3 || match.getWinnerId() == null)) {
                throw new BusinessException("上一轮须全部结束并决出胜者，才可抽签下一轮");
            }
            players = new ArrayList<>(previous.stream().map(SportMatch::getWinnerId).distinct().toList());
        }
        if (players.size() < 2 || players.size() % 2 != 0) {
            throw new BusinessException("自动抽签需要至少两位且人数为偶数，单数时请手动编排");
        }
        Collections.shuffle(players);
        List<SportMatch> matches = new ArrayList<>();
        for (int i = 0; i < players.size(); i += 2) {
            SportMatch match = new SportMatch();
            match.setEventId(schedule.getEventId());
            match.setSportItemId(schedule.getSportItemId());
            match.setScheduleId(scheduleId);
            match.setRoundName(schedule.getScheduleName());
            match.setGroupNo(schedule.getGroupNo());
            match.setPlayer1Id(players.get(i));
            match.setPlayer2Id(players.get(i + 1));
            applySchedule(match, schedule);
            matches.add(match);
        }
        this.saveBatch(matches);
        return matches.size();
    }

    private void requireRosterReady(Event event, Long itemId, Integer roundNo) {
        if (roundNo != null && roundNo > 1) return;
        if (event.getRegEndDate() != null && !LocalDate.now().isAfter(event.getRegEndDate())) {
            throw new BusinessException("报名截止后才能编排首轮对阵");
        }
        if (registrationMapper.selectCount(new LambdaQueryWrapper<Registration>()
                .eq(Registration::getEventId, event.getId()).eq(Registration::getSportItemId, itemId)
                .eq(Registration::getStatus, 1)) > 0) {
            throw new BusinessException("请先处理该项目全部待审核报名");
        }
    }

    /**
     * 双方比分都填写时自动判定胜者并结束比赛
     */
    private void fillWinner(SportMatch match) {
        Integer s1 = match.getScore1();
        Integer s2 = match.getScore2();
        if (s1 == null || s2 == null) {
            return;
        }
        if (s1 > s2) {
            match.setWinnerId(match.getPlayer1Id());
        } else if (s1 < s2) {
            match.setWinnerId(match.getPlayer2Id());
        } else {
            match.setWinnerId(null);
        }
        match.setStatus(3);
    }

    private List<SportMatchVO> convertToVOList(List<SportMatch> matches) {
        if (matches.isEmpty()) {
            return List.of();
        }
        Set<Long> eventIds = matches.stream().map(SportMatch::getEventId).collect(Collectors.toSet());
        Set<Long> itemIds = matches.stream().map(SportMatch::getSportItemId).collect(Collectors.toSet());
        Set<Long> userIds = matches.stream()
                .flatMap(m -> java.util.stream.Stream.of(m.getPlayer1Id(), m.getPlayer2Id(), m.getWinnerId()))
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());

        Map<Long, Event> eventMap = eventService.listByIds(eventIds).stream()
                .collect(Collectors.toMap(Event::getId, e -> e));
        Map<Long, SportItem> itemMap = sportItemService.listByIds(itemIds).stream()
                .collect(Collectors.toMap(SportItem::getId, s -> s));
        Map<Long, SysUser> userMap = userIds.isEmpty() ? Map.of()
                : sysUserService.listByIds(userIds).stream().collect(Collectors.toMap(SysUser::getId, u -> u));

        return matches.stream().map(match -> {
            SportMatchVO vo = new SportMatchVO();
            BeanUtils.copyProperties(match, vo);

            Event event = eventMap.get(match.getEventId());
            if (event != null) {
                vo.setEventName(event.getName());
            }
            SportItem item = itemMap.get(match.getSportItemId());
            if (item != null) {
                vo.setSportItemName(item.getName());
            }
            vo.setPlayer1Name(roster.entryName(match.getSportItemId(), match.getPlayer1Id(), userName(userMap.get(match.getPlayer1Id()))));
            vo.setPlayer2Name(roster.entryName(match.getSportItemId(), match.getPlayer2Id(), userName(userMap.get(match.getPlayer2Id()))));
            vo.setWinnerName(match.getWinnerId() == null ? null : roster.entryName(match.getSportItemId(), match.getWinnerId(), userName(userMap.get(match.getWinnerId()))));
            vo.setStatusName(statusName(match.getStatus()));
            return vo;
        }).collect(Collectors.toList());
    }

    private String userName(SysUser user) {
        if (user == null) {
            return null;
        }
        return StringUtils.hasText(user.getRealName()) ? user.getRealName() : user.getUsername();
    }

    private String statusName(Integer status) {
        if (status == null) {
            return "";
        }
        return switch (status) {
            case 1 -> "未开始";
            case 2 -> "进行中";
            case 3 -> "已结束";
            case 4 -> "已取消";
            default -> String.valueOf(status);
        };
    }
}
