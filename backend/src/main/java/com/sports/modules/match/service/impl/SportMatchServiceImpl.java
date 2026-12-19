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
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Collections;
import com.sports.modules.match.entity.SportMatch;
import com.sports.modules.match.mapper.SportMatchMapper;
import com.sports.modules.match.service.SportMatchService;
import com.sports.modules.match.vo.SportMatchVO;
import com.sports.modules.match.vo.PublishedMatchVO;
import com.sports.modules.sportitem.entity.SportItem;
import com.sports.modules.sportitem.service.SportItemService;
import com.sports.modules.system.entity.SysUser;
import com.sports.modules.system.service.SysUserService;
import com.sports.security.util.SecurityUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.BeanUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.List;
import java.util.LinkedHashSet;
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
    private final com.sports.modules.sportitem.service.ProjectCoachAccess projectCoaches;

    @Override
    public IPage<SportMatchVO> pageMatches(Integer current, Integer size, Long eventId,
                                           Long sportItemId, Long scheduleId, Integer roundNo, Integer status, List<Long> sportItemIds, boolean onlyMine) {
        Page<SportMatch> page = new Page<>(current, size);
        LambdaQueryWrapper<SportMatch> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(eventId != null, SportMatch::getEventId, eventId)
                .eq(sportItemId != null, SportMatch::getSportItemId, sportItemId)
                .eq(scheduleId != null, SportMatch::getScheduleId, scheduleId)
                .eq(roundNo != null, SportMatch::getRoundNo, roundNo)
                .eq(status != null, SportMatch::getStatus, status)
                .orderByAsc(SportMatch::getMatchTime)
                .orderByAsc(SportMatch::getId);
        if (sportItemIds != null) {
            // 成绩页按“当前负责 / 历史负责”传入本次可查看的项目范围；空集合表示无项目可查
            List<Long> scopedIds = sportItemIds.stream().filter(id -> id != null && id > 0).distinct().toList();
            if (scopedIds.isEmpty()) wrapper.eq(SportMatch::getId, -1L);
            else wrapper.in(SportMatch::getSportItemId, scopedIds);
        }
        if (onlyMine && SecurityUtils.isTeacher()) {
            List<Long> owned = projectCoaches.assignedProjectIds(SecurityUtils.getUserId());
            if (owned.isEmpty()) {
                wrapper.eq(SportMatch::getId, -1L);
            } else {
                wrapper.in(SportMatch::getSportItemId, owned);
            }
        }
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
        requireOrganizer();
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
        boolean changingPlayers = !Objects.equals(existing.getPlayer1Id(), match.getPlayer1Id())
                || !Objects.equals(existing.getPlayer2Id(), match.getPlayer2Id());
        boolean changingScores = !Objects.equals(existing.getScore1(), match.getScore1())
                || !Objects.equals(existing.getScore2(), match.getScore2());
        if (SecurityUtils.isEventOrganizer()) {
            if (changingScores) {
                throw new BusinessException(ResultCode.FORBIDDEN.getCode(), "比赛比分请由体育项目负责人在开赛后录入");
            }
        } else if (SecurityUtils.isTeacher()) {
            projectCoaches.requireAssigned(existing.getSportItemId());
            if (changingPlayers) {
                throw new BusinessException(ResultCode.FORBIDDEN.getCode(), "对阵双方由赛事组织者编排，体育项目负责人仅负责录入比分");
            }
        } else {
            throw new BusinessException(ResultCode.FORBIDDEN);
        }
        validate(match, existing);
        fillWinner(match);
        requireUnchangedWinnerIfAdvanced(existing, match.getWinnerId());
        this.updateById(match);
        if (match.getScheduleId() != null && match.getScore1() != null && match.getScore2() != null) {
            syncScheduleProgress(match.getScheduleId());
        }
    }

    private void syncScheduleProgress(Long scheduleId) {
        Schedule schedule = scheduleMapper.selectById(scheduleId);
        if (schedule == null || !List.of(1, 2).contains(schedule.getStatus())) {
            return;
        }
        long total = this.count(new LambdaQueryWrapper<SportMatch>()
                .eq(SportMatch::getScheduleId, scheduleId).ne(SportMatch::getStatus, 4));
        long finished = this.count(new LambdaQueryWrapper<SportMatch>()
                .eq(SportMatch::getScheduleId, scheduleId).eq(SportMatch::getStatus, 3));
        int nextStatus = (total > 0 && finished >= total) ? 3 : 2;
        if (!Integer.valueOf(nextStatus).equals(schedule.getStatus())) {
            scheduleMapper.update(null, new com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper<Schedule>()
                    .eq(Schedule::getId, scheduleId)
                    .set(Schedule::getStatus, nextStatus));
        }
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
        requireOrganizer();
        SportMatch match = lockMatch(id);
        if (!Integer.valueOf(1).equals(match.getStatus())) {
            throw new BusinessException("只能删除未开始的对阵");
        }
        if (match.getScheduleId() != null && Boolean.TRUE.equals(requireSchedule(match.getScheduleId()).getMatchesPublished())) {
            throw new BusinessException("请先撤回本轮对阵");
        }
        this.removeById(id);
    }

    private void requireOrganizer() {
        if (!SecurityUtils.isEventOrganizer()) {
            throw new BusinessException(ResultCode.FORBIDDEN.getCode(), "对阵编排与发布仅限赛事组织者操作");
        }
    }

    private SportMatch lockMatch(Long id) {
        SportMatch old = this.getById(id);
        if (old == null) {
            throw new BusinessException(ResultCode.NOT_FOUND);
        }
        if (SecurityUtils.isTeacher()) {
            Event event = eventAccess.lock(old.getEventId());
            eventAccess.requireCompetitionOperator(event);
            if (event.getStatus() != EventAccess.ONGOING) {
                throw new BusinessException("仅进行中的赛事允许录入或修改比分");
            }
            projectCoaches.requireAssigned(old.getSportItemId());
        } else {
            eventAccess.requireCompetitionOperator(eventAccess.lockActive(old.getEventId()));
        }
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
                || item == null || !item.needsMatch()) {
            throw new BusinessException("所选赛程必须属于该赛事和对抗项目");
        }
        List<Long> players = approvedPlayers(match.getEventId(), match.getSportItemId());
        if (match.getPlayer1Id() == null || match.getPlayer2Id() == null
                || Objects.equals(match.getPlayer1Id(), match.getPlayer2Id())
                || !players.contains(match.getPlayer1Id()) || !players.contains(match.getPlayer2Id())) {
            throw new BusinessException("请选择两位不同且已通过审核的选手");
        }
        boolean changingPlayers = existing == null
                || !Objects.equals(existing.getPlayer1Id(), match.getPlayer1Id())
                || !Objects.equals(existing.getPlayer2Id(), match.getPlayer2Id());
        if (changingPlayers && (schedule.getStatus() != 1 || item.getStatus() != 1
                || Boolean.TRUE.equals(schedule.getMatchesPublished()))) {
            throw new BusinessException("请在赛程开始前、对阵未发布时编排参赛双方");
        }
        List<Long> pair = List.of(match.getPlayer1Id(), match.getPlayer2Id());
        if (changingPlayers && roundOf(schedule) > 1
                && !roundPlayers(schedule.getEventId(), schedule.getSportItemId(), roundOf(schedule)).containsAll(pair)) {
            throw new BusinessException("请选择上一轮已晋级的参赛者");
        }
        if (changingPlayers && this.count(roundMatches(schedule.getEventId(), schedule.getSportItemId(), roundOf(schedule))
                .ne(match.getId() != null, SportMatch::getId, match.getId())
                .and(query -> query.in(SportMatch::getPlayer1Id, pair).or().in(SportMatch::getPlayer2Id, pair))) > 0) {
            throw new BusinessException("同一轮已有这两位参赛者中的一位，请检查已编排的场次");
        }
        Integer first = match.getScore1();
        Integer second = match.getScore2();
        if ((first == null) != (second == null) || (first != null && (first < 0 || second < 0))) {
            throw new BusinessException("请同时填写双方的有效比分");
        }
        if (first != null) {
            Event event = eventService.getById(match.getEventId());
            if (event == null || event.getStatus() != EventAccess.ONGOING) {
                throw new BusinessException("仅进行中的赛事允许录入或修改比分");
            }
            if (!Boolean.TRUE.equals(schedule.getMatchesPublished())) {
                throw new BusinessException("请先由赛事组织者发布本轮对阵后再录入比分");
            }
        }
        if (first == null && existing != null && Integer.valueOf(3).equals(existing.getStatus())) {
            throw new BusinessException("已结束对阵必须保留比分");
        }
        applySchedule(match, schedule);
    }

    private void applySchedule(SportMatch match, Schedule schedule) {
        match.setRoundName(schedule.getScheduleName());
        match.setGroupNo(schedule.getGroupNo());
        match.setRoundNo(roundOf(schedule));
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
    @Transactional(rollbackFor = Exception.class, isolation = org.springframework.transaction.annotation.Isolation.READ_COMMITTED)
    public int generateMatches(Long scheduleId) {
        GenerationContext context = prepareGeneration(scheduleId);
        List<Long> players = new ArrayList<>(context.players());
        Collections.shuffle(players);
        return saveGenerated(context, players);
    }

    private record GenerationContext(List<Schedule> slots, List<Long> players) {}

    private GenerationContext prepareGeneration(Long scheduleId) {
        requireOrganizer();
        // After waiting for the event lock, re-read committed round state. A repeatable-read
        // snapshot taken by the initial schedule lookup could otherwise permit a second import.
        Schedule initial = requireSchedule(scheduleId);
        Event event = eventAccess.lockActive(initial.getEventId());
        eventAccess.requireCompetitionOperator(event);
        Schedule schedule = requireSchedule(scheduleId);
        SportItem item = sportItemService.getById(schedule.getSportItemId());
        int roundNo = roundOf(schedule);
        List<Schedule> slots = roundSlots(event.getId(), schedule.getSportItemId(), roundNo);
        if (item == null || !item.needsMatch() || item.getStatus() != 1
                || slots.isEmpty() || slots.stream().anyMatch(slot -> slot.getStatus() != 1
                    || Boolean.TRUE.equals(slot.getMatchesPublished()))
                || this.count(roundMatches(event.getId(), schedule.getSportItemId(), roundNo)) > 0) {
            throw new BusinessException("本轮已有对阵、已经发布或已开始，请查看已编排场次");
        }
        requireRosterReady(event, schedule.getSportItemId(), roundNo);
        List<Long> players = new ArrayList<>(roundPlayers(event.getId(), schedule.getSportItemId(), roundNo));
        if (players.size() < 2 || players.size() % 2 != 0) {
            throw new BusinessException("自动抽签需要至少两位且人数为偶数，单数时请手动编排");
        }
        if (slots.size() > players.size() / 2) {
            throw new BusinessException("本轮预留的场次多于对阵数，请先调整场次");
        }
        return new GenerationContext(slots, players);
    }

    private int saveGenerated(GenerationContext context, List<Long> players) {
        List<Schedule> slots = context.slots();
        List<SportMatch> matches = new ArrayList<>();
        for (int i = 0; i < players.size(); i += 2) {
            Schedule slot = slots.get((i / 2) % slots.size());
            SportMatch match = new SportMatch();
            match.setEventId(slot.getEventId());
            match.setSportItemId(slot.getSportItemId());
            match.setScheduleId(slot.getId());
            match.setPlayer1Id(players.get(i));
            match.setPlayer2Id(players.get(i + 1));
            applySchedule(match, slot);
            matches.add(match);
        }
        this.saveBatch(matches);
        return matches.size();
    }

    private List<com.sports.modules.sportitem.service.ProjectCoachAccess.Participant> importParticipants(GenerationContext context) {
        List<Long> eligible = context.players();
        var participants = projectCoaches.participants(context.slots().get(0).getSportItemId()).stream()
                .filter(person -> eligible.contains(person.userId())).toList();
        if (participants.size() != eligible.size()) {
            throw new BusinessException("本轮部分参赛账号或报名已失效，请先核对完整名单");
        }
        return participants;
    }

    @Override
    @Transactional(rollbackFor = Exception.class, isolation = org.springframework.transaction.annotation.Isolation.READ_COMMITTED)
    public List<com.sports.modules.match.dto.MatchRosterRow> importTemplate(Long scheduleId) {
        GenerationContext context = prepareGeneration(scheduleId);
        return importParticipants(context).stream().map(person -> {
            var row = new com.sports.modules.match.dto.MatchRosterRow();
            row.setStudentNo(person.studentNo()); row.setName(person.realName()); row.setTeamName(person.teamName());
            return row;
        }).toList();
    }

    @Override
    @Transactional(rollbackFor = Exception.class, isolation = org.springframework.transaction.annotation.Isolation.READ_COMMITTED)
    public List<ImportPair> previewImport(Long scheduleId, org.springframework.web.multipart.MultipartFile file) {
        GenerationContext context = prepareGeneration(scheduleId);
        var participants = importParticipants(context);
        List<Long> ordered = com.sports.modules.match.service.MatchRosterImport.parse(file, participants);
        var names = participants.stream().collect(Collectors.toMap(
                com.sports.modules.sportitem.service.ProjectCoachAccess.Participant::userId,
                p -> StringUtils.hasText(p.teamName()) ? p.teamName() + "（" + p.realName() + "）" : p.realName()));
        List<ImportPair> preview = new ArrayList<>();
        for (int i = 0; i < ordered.size(); i += 2) {
            Schedule slot = context.slots().get((i / 2) % context.slots().size());
            preview.add(new ImportPair(names.get(ordered.get(i)), names.get(ordered.get(i + 1)),
                    slot.getScheduleName(), slot.getMatchDate() + " " + slot.getStartTime(), slot.getLocation()));
        }
        return preview;
    }

    @Override
    @Transactional(rollbackFor = Exception.class, isolation = org.springframework.transaction.annotation.Isolation.READ_COMMITTED)
    public int importMatches(Long scheduleId, org.springframework.web.multipart.MultipartFile file) {
        GenerationContext context = prepareGeneration(scheduleId);
        List<Long> ordered = com.sports.modules.match.service.MatchRosterImport.parse(file, importParticipants(context));
        return saveGenerated(context, ordered);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void changePublication(Long eventId, Long sportItemId, int roundNo, boolean published) {
        requireOrganizer();
        Event event = eventAccess.lock(eventId);
        eventAccess.requireCompetitionOperator(event);
        if (!List.of(EventAccess.REGISTRATION, EventAccess.ONGOING).contains(event.getStatus())) {
            throw new BusinessException("只能处理未结束且已发布赛事的对阵");
        }
        SportItem item = sportItemService.getById(sportItemId);
        if (item == null || !item.needsMatch() || !Objects.equals(item.getEventId(), eventId) || roundNo < 1) {
            throw new BusinessException("请选择有效的对抗项目和轮次");
        }
        List<Schedule> slots = roundSlots(eventId, sportItemId, roundNo);
        if (slots.isEmpty()) throw new BusinessException("请先安排本轮赛程");
        if (slots.stream().allMatch(slot -> Boolean.TRUE.equals(slot.getMatchesPublished()) == published)) return;
        if (published) {
            requireRosterReady(event, sportItemId, roundNo);
            List<Long> slotIds = slots.stream().map(Schedule::getId).toList();
            List<SportMatch> matches = this.list(roundMatches(eventId, sportItemId, roundNo)
                    .in(SportMatch::getScheduleId, slotIds));
            Set<Long> pairedSlots = matches.stream().map(SportMatch::getScheduleId).collect(Collectors.toSet());
            if (slots.stream().anyMatch(slot -> !pairedSlots.contains(slot.getId()))) {
                throw new BusinessException("本轮仍有场次未编排对阵");
            }
            long distinctPlayers = matches.stream()
                    .flatMap(match -> java.util.stream.Stream.of(match.getPlayer1Id(), match.getPlayer2Id()))
                    .distinct().count();
            if (distinctPlayers != 2L * matches.size()) {
                throw new BusinessException("本轮有重复参赛者，请修正后再发布");
            }
        } else if (slots.stream().anyMatch(slot -> slot.getStatus() != 1)) {
            throw new BusinessException("已开始或结束的轮次不能撤回");
        }
        scheduleMapper.update(null, new com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper<Schedule>()
                .in(Schedule::getId, slots.stream().map(Schedule::getId).toList())
                .set(Schedule::getPublished, published)
                .set(Schedule::getMatchesPublished, published));
    }

    @Override
    @Transactional(readOnly = true)
    public List<PublishedMatchVO> publishedForSchedule(Long scheduleId) {
        Schedule schedule = requireSchedule(scheduleId);
        eventAccess.requireVisible(schedule.getEventId());
        if (!Boolean.TRUE.equals(schedule.getMatchesPublished())) {
            throw new BusinessException(ResultCode.NOT_FOUND);
        }
        return convertToVOList(this.list(new LambdaQueryWrapper<SportMatch>()
                .eq(SportMatch::getScheduleId, scheduleId).ne(SportMatch::getStatus, 4).orderByAsc(SportMatch::getId)))
                .stream().map(row -> new PublishedMatchVO(row.getId(), row.getPlayer1Name(), row.getPlayer2Name(),
                        row.getScore1(), row.getScore2(), row.getWinnerName(), row.getStatusName())).toList();
    }

    private List<Schedule> roundSlots(Long eventId, Long itemId, int roundNo) {
        return scheduleMapper.selectList(new LambdaQueryWrapper<Schedule>().eq(Schedule::getEventId, eventId)
                .eq(Schedule::getSportItemId, itemId).apply("COALESCE(round_no, 1) = {0}", roundNo)
                .ne(Schedule::getStatus, 4).orderByAsc(Schedule::getMatchDate, Schedule::getStartTime, Schedule::getId));
    }

    private LambdaQueryWrapper<SportMatch> roundMatches(Long eventId, Long itemId, int roundNo) {
        return new LambdaQueryWrapper<SportMatch>().eq(SportMatch::getEventId, eventId)
                .eq(SportMatch::getSportItemId, itemId).apply("COALESCE(round_no, 1) = {0}", roundNo)
                .ne(SportMatch::getStatus, 4);
    }

    private List<Long> roundPlayers(Long eventId, Long itemId, int roundNo) {
        if (roundNo == 1) return approvedPlayers(eventId, itemId);
        List<SportMatch> previous = this.list(roundMatches(eventId, itemId, roundNo - 1));
        Set<Long> completedSlots = previous.stream().map(SportMatch::getScheduleId).collect(Collectors.toSet());
        if (previous.isEmpty() || previous.stream().anyMatch(match -> match.getStatus() != 3 || match.getWinnerId() == null)
                || roundSlots(eventId, itemId, roundNo - 1).stream().anyMatch(slot -> !completedSlots.contains(slot.getId()))) {
            throw new BusinessException("上一轮须全部结束并决出胜者，才能编排下一轮");
        }
        // 淘汰赛人数不是 2 的幂时按签位轮空：上一轮没有实际对阵的参赛者也进入下一轮。
        // 轮空不在 sport_match 中造一条假比赛，而是根据上一轮参赛范围和已编排双方推算。
        return advancingEntrants(roundPlayers(eventId, itemId, roundNo - 1), previous);
    }

    static List<Long> advancingEntrants(List<Long> previousEntrants, List<SportMatch> previousMatches) {
        Set<Long> advanced = new LinkedHashSet<>();
        Set<Long> played = new HashSet<>();
        for (SportMatch match : previousMatches) {
            if (match.getWinnerId() != null) advanced.add(match.getWinnerId());
            played.add(match.getPlayer1Id());
            played.add(match.getPlayer2Id());
        }
        for (Long entrant : previousEntrants) {
            if (!played.contains(entrant)) advanced.add(entrant);
        }
        return new ArrayList<>(advanced);
    }

    private int roundOf(Schedule schedule) {
        return Objects.requireNonNullElse(schedule.getRoundNo(), 1);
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

        Set<Long> scheduleIds = matches.stream().map(SportMatch::getScheduleId)
                .filter(Objects::nonNull).collect(Collectors.toSet());
        Map<Long, Event> eventMap = eventService.listByIds(eventIds).stream()
                .collect(Collectors.toMap(Event::getId, e -> e));
        Map<Long, SportItem> itemMap = sportItemService.listByIds(itemIds).stream()
                .collect(Collectors.toMap(SportItem::getId, s -> s));
        Map<Long, Schedule> scheduleMap = scheduleIds.isEmpty() ? Map.of()
                : scheduleMapper.selectBatchIds(scheduleIds).stream().collect(Collectors.toMap(Schedule::getId, s -> s));
        Map<Long, SysUser> userMap = userIds.isEmpty() ? Map.of()
                : sysUserService.listByIds(userIds).stream().collect(Collectors.toMap(SysUser::getId, u -> u));

        return matches.stream().map(match -> {
            SportMatchVO vo = new SportMatchVO();
            BeanUtils.copyProperties(match, vo);

            Event event = eventMap.get(match.getEventId());
            if (event != null) {
                vo.setEventName(event.getName());
                vo.setEventStatus(event.getStatus());
            }
            Schedule schedule = match.getScheduleId() == null ? null : scheduleMap.get(match.getScheduleId());
            if (schedule != null) {
                vo.setMatchesPublished(Boolean.TRUE.equals(schedule.getMatchesPublished()));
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
