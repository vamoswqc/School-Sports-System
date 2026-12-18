package com.sports.modules.schedule.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.sports.common.exception.BusinessException;
import com.sports.common.result.ResultCode;
import com.sports.modules.event.entity.Event;
import com.sports.modules.event.service.EventAccess;
import com.sports.modules.match.entity.SportMatch;
import com.sports.modules.match.mapper.SportMatchMapper;
import com.sports.modules.registration.entity.Registration;
import com.sports.modules.registration.mapper.RegistrationMapper;
import com.sports.modules.schedule.dto.AutoScheduleDTO;
import com.sports.modules.schedule.entity.Schedule;
import com.sports.modules.schedule.mapper.ScheduleMapper;
import com.sports.modules.schedule.vo.AutoScheduleResultVO;
import com.sports.modules.sportitem.entity.SportItem;
import com.sports.modules.sportitem.service.ProjectCoachAccess;
import com.sports.modules.sportitem.service.SportItemService;
import com.sports.security.util.SecurityUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * 赛事组委会一键自动统筹排程服务（支持淘汰对阵、多方单循环、分组排名赛、多方同场赛）
 */
@Service
@RequiredArgsConstructor
public class AutoScheduleService {

    private final EventAccess eventAccess;
    private final SportItemService sportItemService;
    private final ScheduleMapper scheduleMapper;
    private final SportMatchMapper sportMatchMapper;
    private final RegistrationMapper registrationMapper;
    private final ProjectCoachAccess projectCoaches;
    private final JdbcTemplate jdbcTemplate;

    private record TimeSlot(LocalDate date, LocalTime start, LocalTime end) {}

    private record EntryParticipant(Long registrationId, Long captainUserId, String displayName, Set<Long> memberUserIds) {}

    private record PlannedUnit(
            SportItem item,
            String scheduleName,
            int roundNo,
            String groupNo,
            Set<Long> athletes,
            EntryParticipant player1,
            EntryParticipant player2,
            List<EntryParticipant> groupParticipants
    ) {}

    @Transactional(rollbackFor = Exception.class)
    public AutoScheduleResultVO autoArrange(AutoScheduleDTO dto) {
        if (!SecurityUtils.isEventOrganizer()) {
            throw new BusinessException(ResultCode.FORBIDDEN.getCode(), "一键排赛程仅限赛事组织者操作");
        }
        Event event = eventAccess.lockActive(dto.getEventId());
        if (event.getRegEndDate() != null && !LocalDate.now().isAfter(event.getRegEndDate())) {
            throw new BusinessException("报名截止后才能一键编排赛程");
        }
        Long pending = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM registration WHERE event_id=? AND status=1 AND is_deleted=0",
                Long.class, event.getId());
        if (pending != null && pending > 0) {
            throw new BusinessException("该赛事还有 " + pending + " 条待审核报名，请先完成全部审核后再一键排赛程");
        }
        if (event.getStartDate() == null || event.getEndDate() == null
                || event.getEndDate().isBefore(event.getStartDate())) {
            throw new BusinessException("请先完善有效的赛事起止日期");
        }

        int slotMinutes = Objects.requireNonNullElse(dto.getSlotMinutes(), 45);
        int breakMinutes = Objects.requireNonNullElse(dto.getBreakMinutes(), 15);
        LocalTime dayStart = Objects.requireNonNullElse(dto.getDayStart(), LocalTime.of(8, 30));
        LocalTime dayEnd = Objects.requireNonNullElse(dto.getDayEnd(), LocalTime.of(18, 0));
        if (!dayStart.isBefore(dayEnd)) {
            throw new BusinessException("每日排程开始时间必须早于结束时间");
        }
        boolean overwriteDrafts = !Boolean.FALSE.equals(dto.getOverwriteDrafts());

        if (overwriteDrafts) {
            List<Schedule> drafts = scheduleMapper.selectList(new LambdaQueryWrapper<Schedule>()
                    .eq(Schedule::getEventId, event.getId())
                    .eq(Schedule::getStatus, 1)
                    .eq(Schedule::getPublished, false)
                    .eq(Schedule::getMatchesPublished, false));
            if (!drafts.isEmpty()) {
                List<Long> draftIds = drafts.stream().map(Schedule::getId).toList();
                String placeholders = String.join(",", Collections.nCopies(draftIds.size(), "?"));
                jdbcTemplate.update("DELETE FROM schedule_participant WHERE schedule_id IN (" + placeholders + ")",
                        draftIds.toArray());
                sportMatchMapper.delete(new LambdaQueryWrapper<SportMatch>()
                        .in(SportMatch::getScheduleId, draftIds)
                        .eq(SportMatch::getStatus, 1));
                scheduleMapper.deleteBatchIds(draftIds);
            }
        }

        List<Schedule> existingSchedules = scheduleMapper.selectList(new LambdaQueryWrapper<Schedule>()
                .eq(Schedule::getEventId, event.getId())
                .in(Schedule::getStatus, 1, 2, 3));
        Set<Long> alreadyScheduledItems = new HashSet<>();
        for (Schedule s : existingSchedules) {
            alreadyScheduledItems.add(s.getSportItemId());
        }

        List<SportItem> activeItems = sportItemService.list(new LambdaQueryWrapper<SportItem>()
                .eq(SportItem::getEventId, event.getId())
                .eq(SportItem::getStatus, 1)
                .orderByAsc(SportItem::getId));

        List<AutoScheduleResultVO.SkippedItem> skippedItems = new ArrayList<>();
        List<String> warnings = new ArrayList<>();

        List<SportItem> targetItems = new ArrayList<>();
        for (SportItem item : activeItems) {
            if (alreadyScheduledItems.contains(item.getId())) {
                skippedItems.add(new AutoScheduleResultVO.SkippedItem(item.getId(), item.getName(), "已有已发布或进行中赛程"));
            } else {
                targetItems.add(item);
            }
        }

        Map<Long, List<EntryParticipant>> itemEntries = loadApprovedParticipants(event.getId());
        List<ProjectCoachAccess.Coach> peTeachers = projectCoaches.coaches();
        if (peTeachers.isEmpty()) {
            warnings.add("当前暂无已启用的体育学院/体育部教师，执裁裁判留空待手动指定");
        }

        List<PlannedUnit> units = new ArrayList<>();
        Set<Long> scheduledItemSet = new HashSet<>();
        for (SportItem item : targetItems) {
            List<EntryParticipant> entries = itemEntries.getOrDefault(item.getId(), List.of());
            String format = item.effectiveFormat();
            switch (format) {
                case "ROUND_ROBIN" -> {
                    if (entries.size() < 2) {
                        skippedItems.add(new AutoScheduleResultVO.SkippedItem(item.getId(), item.getName(), "单循环赛通过报名不足 2 人/队，暂不排程"));
                        continue;
                    }
                    buildRoundRobinUnits(item, entries, units, warnings);
                    scheduledItemSet.add(item.getId());
                }
                case "KNOCKOUT" -> {
                    if (entries.size() < 2) {
                        skippedItems.add(new AutoScheduleResultVO.SkippedItem(item.getId(), item.getName(), "对抗项目通过报名不足 2 人/队，暂不排程"));
                        continue;
                    }
                    List<EntryParticipant> shuffled = new ArrayList<>(entries);
                    Collections.shuffle(shuffled);
                    int matchCount = shuffled.size() / 2;
                    String roundName = roundNameForCount(shuffled.size());
                    for (int i = 0; i < matchCount; i++) {
                        EntryParticipant p1 = shuffled.get(i * 2);
                        EntryParticipant p2 = shuffled.get(i * 2 + 1);
                        Set<Long> unitAthletes = new HashSet<>(p1.memberUserIds());
                        unitAthletes.addAll(p2.memberUserIds());
                        units.add(new PlannedUnit(item, roundName, 1, "第" + (i + 1) + "场", unitAthletes, p1, p2, List.of()));
                    }
                    if (shuffled.size() % 2 == 1) {
                        EntryParticipant bye = shuffled.get(shuffled.size() - 1);
                        warnings.add("项目「" + item.getName() + "」参赛人数/队数为奇数，选手「" + bye.displayName() + "」首轮暂未配对，请手动微调");
                    }
                    scheduledItemSet.add(item.getId());
                }
                case "MULTI_PARTY" -> {
                    if (entries.size() < 2) {
                        skippedItems.add(new AutoScheduleResultVO.SkippedItem(item.getId(), item.getName(), "多方同场赛通过报名不足 2 人/队，暂不排程"));
                        continue;
                    }
                    if (entries.size() <= 8) {
                        Set<Long> unitAthletes = new HashSet<>();
                        entries.forEach(e -> unitAthletes.addAll(e.memberUserIds()));
                        units.add(new PlannedUnit(item, "决赛", 1, "A组", unitAthletes, null, null, List.copyOf(entries)));
                    } else {
                        int groupSize = 6;
                        int groupIndex = 1;
                        for (int i = 0; i < entries.size(); i += groupSize) {
                            List<EntryParticipant> chunk = entries.subList(i, Math.min(i + groupSize, entries.size()));
                            Set<Long> unitAthletes = new HashSet<>();
                            chunk.forEach(e -> unitAthletes.addAll(e.memberUserIds()));
                            units.add(new PlannedUnit(item, "分组赛", 1, "第" + groupIndex + "组", unitAthletes, null, null, List.copyOf(chunk)));
                            groupIndex++;
                        }
                    }
                    scheduledItemSet.add(item.getId());
                }
                default -> { // RANKING
                    if (entries.isEmpty()) {
                        skippedItems.add(new AutoScheduleResultVO.SkippedItem(item.getId(), item.getName(), "暂无已通过审核的报名"));
                        continue;
                    }
                    boolean splitHeats = List.of("TRACK", "WATER", "SWIMMING").contains(item.getType()) && entries.size() > 8;
                    if (splitHeats) {
                        int heatSize = 8;
                        int groupIndex = 1;
                        for (int i = 0; i < entries.size(); i += heatSize) {
                            List<EntryParticipant> chunk = entries.subList(i, Math.min(i + heatSize, entries.size()));
                            Set<Long> unitAthletes = new HashSet<>();
                            chunk.forEach(e -> unitAthletes.addAll(e.memberUserIds()));
                            units.add(new PlannedUnit(item, "预赛", 1, "第" + groupIndex + "组", unitAthletes, null, null, List.copyOf(chunk)));
                            groupIndex++;
                        }
                    } else {
                        Set<Long> unitAthletes = new HashSet<>();
                        entries.forEach(e -> unitAthletes.addAll(e.memberUserIds()));
                        units.add(new PlannedUnit(item, "决赛", 1, "A组", unitAthletes, null, null, List.copyOf(entries)));
                    }
                    scheduledItemSet.add(item.getId());
                }
            }
        }

        if (units.isEmpty()) {
            return new AutoScheduleResultVO(0, 0, 0, skippedItems, warnings);
        }

        units.sort(Comparator.comparingInt((PlannedUnit u) -> u.roundNo())
                .thenComparing(u -> !u.item().needsMatch())
                .thenComparing(u -> -u.athletes().size())
                .thenComparing(u -> u.item().getId()));

        List<TimeSlot> primarySlots = buildSlots(event.getStartDate(), event.getEndDate(), dayStart, dayEnd, slotMinutes, breakMinutes);
        List<TimeSlot> fallbackSlots = buildSlots(event.getStartDate(), event.getEndDate(), LocalTime.of(8, 0), LocalTime.of(21, 0), 30, 0);
        List<TimeSlot> allCandidateSlots = new ArrayList<>(primarySlots);
        for (TimeSlot fb : fallbackSlots) {
            if (!allCandidateSlots.contains(fb)) {
                allCandidateSlots.add(fb);
            }
        }

        List<Schedule> dateActiveSchedules = scheduleMapper.selectList(new LambdaQueryWrapper<Schedule>()
                .ge(Schedule::getMatchDate, event.getStartDate())
                .le(Schedule::getMatchDate, event.getEndDate())
                .in(Schedule::getStatus, 1, 2, 3));

        List<Schedule> occupiedVenueRef = new ArrayList<>(dateActiveSchedules);
        Map<Long, List<TimeSlot>> occupiedAthleteSlots = new HashMap<>();
        for (Schedule s : existingSchedules) {
            if (s.getMatchDate() == null || s.getStartTime() == null || s.getEndTime() == null) continue;
            TimeSlot slot = new TimeSlot(s.getMatchDate(), s.getStartTime(), s.getEndTime());
            Set<Long> athletes = athletesForExistingSchedule(s, itemEntries);
            for (Long uid : athletes) {
                occupiedAthleteSlots.computeIfAbsent(uid, k -> new ArrayList<>()).add(slot);
            }
        }

        Map<Long, Integer> refereeLoad = new HashMap<>();
        for (ProjectCoachAccess.Coach c : peTeachers) {
            refereeLoad.put(c.id(), 0);
        }
        for (Schedule s : existingSchedules) {
            if (s.getRefereeId() != null && refereeLoad.containsKey(s.getRefereeId())) {
                refereeLoad.put(s.getRefereeId(), refereeLoad.get(s.getRefereeId()) + 1);
            }
        }

        int schedulesCreated = 0;
        int matchesCreated = 0;
        Set<String> athleteConflictWarnedItems = new HashSet<>();

        for (PlannedUnit unit : units) {
            List<String> venues = venuePool(unit.item().getType(), event.getLocation());
            Placement chosen = findBestPlacement(unit, allCandidateSlots, venues, peTeachers, refereeLoad, occupiedVenueRef, occupiedAthleteSlots);
            if (chosen == null) {
                skippedItems.add(new AutoScheduleResultVO.SkippedItem(unit.item().getId(), unit.item().getName(), "赛事日期内场地与时段已排满"));
                scheduledItemSet.remove(unit.item().getId());
                continue;
            }
            if (chosen.athleteOverlap() > 0 && athleteConflictWarnedItems.add(unit.item().getName())) {
                warnings.add("项目「" + unit.item().getName() + "」因参赛人数集中或日程较紧，部分场次存在选手兼项时段接近/重叠，请在发布前微调");
            }

            Schedule schedule = new Schedule();
            schedule.setEventId(event.getId());
            schedule.setSportItemId(unit.item().getId());
            schedule.setScheduleName(unit.scheduleName());
            schedule.setRoundNo(unit.roundNo());
            schedule.setGroupNo(unit.groupNo());
            schedule.setMatchDate(chosen.slot().date());
            schedule.setStartTime(chosen.slot().start());
            schedule.setEndTime(chosen.slot().end());
            schedule.setLocation(chosen.venue());
            if (chosen.referee() != null) {
                schedule.setRefereeId(chosen.referee().id());
                schedule.setReferee(chosen.referee().name());
                refereeLoad.put(chosen.referee().id(), refereeLoad.getOrDefault(chosen.referee().id(), 0) + 1);
            }
            schedule.setStatus(1);
            schedule.setPublished(false);
            schedule.setMatchesPublished(false);
            schedule.setRemark("组委会一键自动排程生成（草稿）");
            scheduleMapper.insert(schedule);
            schedulesCreated++;
            occupiedVenueRef.add(schedule);
            for (Long uid : unit.athletes()) {
                occupiedAthleteSlots.computeIfAbsent(uid, k -> new ArrayList<>()).add(chosen.slot());
            }

            if (unit.player1() != null && unit.player2() != null) {
                SportMatch match = new SportMatch();
                match.setEventId(event.getId());
                match.setSportItemId(unit.item().getId());
                match.setScheduleId(schedule.getId());
                match.setRoundNo(unit.roundNo());
                match.setRoundName(unit.scheduleName());
                match.setGroupNo(unit.groupNo());
                match.setPlayer1Id(unit.player1().captainUserId());
                match.setPlayer2Id(unit.player2().captainUserId());
                match.setMatchTime(chosen.slot().date().atTime(chosen.slot().start()));
                match.setLocation(chosen.venue());
                match.setStatus(1);
                sportMatchMapper.insert(match);
                matchesCreated++;
            } else if (!unit.groupParticipants().isEmpty()) {
                for (int i = 0; i < unit.groupParticipants().size(); i++) {
                    EntryParticipant gp = unit.groupParticipants().get(i);
                    jdbcTemplate.update("""
                            INSERT INTO schedule_participant (schedule_id, event_id, sport_item_id, registration_id, user_id, lane_no, result_status)
                            VALUES (?, ?, ?, ?, ?, ?, 'NORMAL')
                            """, schedule.getId(), event.getId(), unit.item().getId(), gp.registrationId(), gp.captainUserId(), i + 1);
                }
            }
        }

        return new AutoScheduleResultVO(schedulesCreated, matchesCreated, scheduledItemSet.size(), skippedItems, warnings);
    }

    /**
     * 贝格尔圆桌法生成单循环赛程（支持奇数自动轮空，轮次上限 10 轮）
     */
    private void buildRoundRobinUnits(SportItem item, List<EntryParticipant> entries,
                                      List<PlannedUnit> units, List<String> warnings) {
        List<EntryParticipant> ring = new ArrayList<>(entries);
        if (ring.size() % 2 == 1) {
            ring.add(null); // 轮空占位
        }
        int n = ring.size();
        int totalRounds = n - 1;
        if (totalRounds > 10) {
            warnings.add("项目「" + item.getName() + "」单循环总轮次为 " + totalRounds + " 轮，已按系统上限生成前 10 轮");
            totalRounds = 10;
        }
        for (int round = 1; round <= totalRounds; round++) {
            int matchIdx = 1;
            for (int i = 0; i < n / 2; i++) {
                EntryParticipant p1 = ring.get(i);
                EntryParticipant p2 = ring.get(n - 1 - i);
                if (p1 == null || p2 == null) {
                    continue;
                }
                Set<Long> unitAthletes = new HashSet<>(p1.memberUserIds());
                unitAthletes.addAll(p2.memberUserIds());
                units.add(new PlannedUnit(item, "第" + round + "轮循环赛", round, "第" + matchIdx + "场",
                        unitAthletes, p1, p2, List.of()));
                matchIdx++;
            }
            // 固定首位，其余顺时针旋转
            EntryParticipant last = ring.remove(n - 1);
            ring.add(1, last);
        }
    }

    private record Placement(TimeSlot slot, String venue, ProjectCoachAccess.Coach referee, int athleteOverlap) {}

    private Placement findBestPlacement(
            PlannedUnit unit,
            List<TimeSlot> slots,
            List<String> venues,
            List<ProjectCoachAccess.Coach> peTeachers,
            Map<Long, Integer> refereeLoad,
            List<Schedule> occupiedVenueRef,
            Map<Long, List<TimeSlot>> occupiedAthleteSlots
    ) {
        Placement fallback = null;
        for (TimeSlot slot : slots) {
            int overlap = countAthleteOverlap(unit.athletes(), slot, occupiedAthleteSlots);
            for (String venue : venues) {
                if (hasVenueConflict(slot, venue, occupiedVenueRef)) continue;
                ProjectCoachAccess.Coach referee = pickFreeReferee(slot, peTeachers, refereeLoad, occupiedVenueRef);
                if (!peTeachers.isEmpty() && referee == null) continue;
                if (overlap == 0) {
                    return new Placement(slot, venue, referee, 0);
                }
                if (fallback == null || overlap < fallback.athleteOverlap()) {
                    fallback = new Placement(slot, venue, referee, overlap);
                }
            }
        }
        return fallback;
    }

    private boolean hasVenueConflict(TimeSlot slot, String venue, List<Schedule> occupied) {
        for (Schedule s : occupied) {
            if (Objects.equals(s.getMatchDate(), slot.date())
                    && Objects.equals(s.getLocation(), venue)
                    && overlaps(slot.start(), slot.end(), s.getStartTime(), s.getEndTime())) {
                return true;
            }
        }
        return false;
    }

    private ProjectCoachAccess.Coach pickFreeReferee(
            TimeSlot slot,
            List<ProjectCoachAccess.Coach> peTeachers,
            Map<Long, Integer> refereeLoad,
            List<Schedule> occupied
    ) {
        if (peTeachers.isEmpty()) return null;
        return peTeachers.stream()
                .filter(c -> occupied.stream().noneMatch(s ->
                        Objects.equals(s.getMatchDate(), slot.date())
                                && Objects.equals(s.getRefereeId(), c.id())
                                && overlaps(slot.start(), slot.end(), s.getStartTime(), s.getEndTime())))
                .min(Comparator.comparingInt(c -> refereeLoad.getOrDefault(c.id(), 0)))
                .orElse(null);
    }

    private int countAthleteOverlap(Set<Long> athletes, TimeSlot slot, Map<Long, List<TimeSlot>> occupiedAthleteSlots) {
        int count = 0;
        for (Long uid : athletes) {
            List<TimeSlot> slots = occupiedAthleteSlots.get(uid);
            if (slots == null) continue;
            for (TimeSlot used : slots) {
                if (Objects.equals(used.date(), slot.date())
                        && overlaps(slot.start(), slot.end(), used.start(), used.end())) {
                    count++;
                    break;
                }
            }
        }
        return count;
    }

    private boolean overlaps(LocalTime aStart, LocalTime aEnd, LocalTime bStart, LocalTime bEnd) {
        if (aStart == null || aEnd == null || bStart == null || bEnd == null) return false;
        return aStart.isBefore(bEnd) && aEnd.isAfter(bStart);
    }

    private List<TimeSlot> buildSlots(LocalDate startDate, LocalDate endDate, LocalTime dayStart, LocalTime dayEnd,
                                      int slotMinutes, int breakMinutes) {
        List<TimeSlot> result = new ArrayList<>();
        LocalTime morningEnd = LocalTime.of(12, 0);
        LocalTime afternoonStart = LocalTime.of(14, 0);
        for (LocalDate date = startDate; !date.isAfter(endDate); date = date.plusDays(1)) {
            if (dayStart.isBefore(morningEnd) && dayEnd.isAfter(afternoonStart)) {
                appendWindowSlots(result, date, dayStart, morningEnd, slotMinutes, breakMinutes);
                appendWindowSlots(result, date, afternoonStart, dayEnd, slotMinutes, breakMinutes);
            } else {
                appendWindowSlots(result, date, dayStart, dayEnd, slotMinutes, breakMinutes);
            }
        }
        return result;
    }

    private void appendWindowSlots(List<TimeSlot> out, LocalDate date, LocalTime start, LocalTime end,
                                   int slotMinutes, int breakMinutes) {
        LocalTime cursor = start;
        while (!cursor.plusMinutes(slotMinutes).isAfter(end)) {
            LocalTime slotEnd = cursor.plusMinutes(slotMinutes);
            out.add(new TimeSlot(date, cursor, slotEnd));
            LocalTime next = slotEnd.plusMinutes(breakMinutes);
            if (!next.isAfter(cursor)) break;
            cursor = next;
        }
    }

    private List<String> venuePool(String itemType, String eventLocation) {
        String base = StringUtils.hasText(eventLocation) ? eventLocation.trim() : null;
        return switch (Objects.toString(itemType, "OTHER")) {
            case "TRACK" -> List.of("田径场直道区", "田径场跑道区");
            case "FIELD" -> List.of("田径场跳远区", "田径场投掷区");
            case "BALL" -> List.of("体育馆1号场", "体育馆2号场", "室外球场1号场", "室外球场2号场");
            case "WATER", "SWIMMING" -> List.of("游泳馆1号池", "游泳馆2号池");
            default -> base != null ? List.of(base, "综合体育馆", "室外综合场地") : List.of("综合体育馆", "室外综合场地");
        };
    }

    private String roundNameForCount(int participants) {
        if (participants <= 2) return "决赛";
        if (participants <= 4) return "半决赛";
        if (participants <= 8) return "1/4决赛";
        return "第1轮";
    }

    private Map<Long, List<EntryParticipant>> loadApprovedParticipants(Long eventId) {
        List<Registration> regs = registrationMapper.selectList(new LambdaQueryWrapper<Registration>()
                .eq(Registration::getEventId, eventId)
                .eq(Registration::getStatus, 2)
                .orderByAsc(Registration::getId));
        if (regs.isEmpty()) return Map.of();

        List<Long> regIds = regs.stream().map(Registration::getId).toList();
        List<Long> captainIds = regs.stream().map(Registration::getUserId).distinct().toList();
        String regPlaceholders = String.join(",", Collections.nCopies(regIds.size(), "?"));
        String userPlaceholders = String.join(",", Collections.nCopies(captainIds.size(), "?"));

        Map<Long, Set<Long>> membersByReg = new HashMap<>();
        List<Map<String, Object>> memberRows = jdbcTemplate.queryForList(
                "SELECT registration_id, user_id FROM registration_member WHERE registration_id IN (" + regPlaceholders + ")",
                regIds.toArray());
        for (Map<String, Object> row : memberRows) {
            Long rid = ((Number) row.get("registration_id")).longValue();
            Long uid = ((Number) row.get("user_id")).longValue();
            membersByReg.computeIfAbsent(rid, k -> new HashSet<>()).add(uid);
        }

        Map<Long, String> userNames = new HashMap<>();
        List<Map<String, Object>> userRows = jdbcTemplate.queryForList(
                "SELECT id, COALESCE(NULLIF(real_name,''),username) AS name FROM sys_user WHERE id IN (" + userPlaceholders + ")",
                captainIds.toArray());
        for (Map<String, Object> row : userRows) {
            userNames.put(((Number) row.get("id")).longValue(), Objects.toString(row.get("name"), ""));
        }

        Map<Long, List<EntryParticipant>> byItem = new HashMap<>();
        for (Registration reg : regs) {
            Set<Long> members = membersByReg.get(reg.getId());
            if (members == null || members.isEmpty()) {
                members = Set.of(reg.getUserId());
            }
            String display = StringUtils.hasText(reg.getTeamName()) ? reg.getTeamName() : userNames.getOrDefault(reg.getUserId(), "参赛者");
            byItem.computeIfAbsent(reg.getSportItemId(), k -> new ArrayList<>())
                    .add(new EntryParticipant(reg.getId(), reg.getUserId(), display, members));
        }
        return byItem;
    }

    private Set<Long> athletesForExistingSchedule(Schedule schedule, Map<Long, List<EntryParticipant>> itemEntries) {
        List<SportMatch> matches = sportMatchMapper.selectList(new LambdaQueryWrapper<SportMatch>()
                .eq(SportMatch::getScheduleId, schedule.getId())
                .ne(SportMatch::getStatus, 4));
        List<EntryParticipant> entries = itemEntries.getOrDefault(schedule.getSportItemId(), List.of());
        if (!matches.isEmpty()) {
            Set<Long> captains = new HashSet<>();
            for (SportMatch m : matches) {
                if (m.getPlayer1Id() != null) captains.add(m.getPlayer1Id());
                if (m.getPlayer2Id() != null) captains.add(m.getPlayer2Id());
            }
            Set<Long> athletes = new HashSet<>();
            for (EntryParticipant entry : entries) {
                if (captains.contains(entry.captainUserId())) {
                    athletes.addAll(entry.memberUserIds());
                }
            }
            return athletes;
        }
        Set<Long> athletes = new HashSet<>();
        entries.forEach(e -> athletes.addAll(e.memberUserIds()));
        return athletes;
    }
}
