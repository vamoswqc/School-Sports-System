package com.sports.modules.result.service.impl;

import com.alibaba.excel.EasyExcel;
import com.alibaba.excel.context.AnalysisContext;
import com.alibaba.excel.event.AnalysisEventListener;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.sports.common.exception.BusinessException;
import com.sports.common.result.PageResult;
import com.sports.common.result.ResultCode;
import com.sports.modules.event.entity.Event;
import com.sports.modules.event.service.EventService;
import com.sports.modules.event.service.EventAccess;
import com.sports.modules.registration.entity.Registration;
import com.sports.modules.registration.mapper.RegistrationMapper;
import com.sports.modules.schedule.entity.Schedule;
import com.sports.modules.schedule.mapper.ScheduleMapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.core.JsonProcessingException;
import org.springframework.jdbc.core.JdbcTemplate;
import com.sports.modules.result.dto.ResultImportRow;
import com.sports.modules.result.entity.CompetitionResult;
import com.sports.modules.result.mapper.CompetitionResultMapper;
import com.sports.modules.result.service.CompetitionResultService;
import com.sports.modules.result.vo.CompetitionResultVO;
import com.sports.modules.result.vo.PublishedResultVO;
import com.sports.modules.sportitem.entity.SportItem;
import com.sports.modules.sportitem.service.ProjectCoachAccess;
import com.sports.modules.sportitem.service.SportItemService;
import com.sports.modules.system.entity.SysUser;
import com.sports.modules.system.service.SysUserService;
import com.sports.security.util.SecurityUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.BeanUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * 比赛成绩 Service 实现
 *
 * @author sports
 */
@Service
@RequiredArgsConstructor
public class CompetitionResultServiceImpl extends ServiceImpl<CompetitionResultMapper, CompetitionResult> implements CompetitionResultService {

    private final EventService eventService;
    private final com.sports.modules.registration.service.RegistrationRoster roster;
    private final EventAccess eventAccess;
    private final RegistrationMapper registrationMapper;
    private final ScheduleMapper scheduleMapper;
    private final JdbcTemplate jdbcTemplate;
    private final ObjectMapper objectMapper;
    private final SportItemService sportItemService;
    private final SysUserService sysUserService;
    private final com.sports.modules.sportitem.service.ProjectCoachAccess projectCoaches;

    @Override
    public IPage<CompetitionResult> pageResults(Integer current, Integer size, Long eventId, Long sportItemId,
                                                Long userId, Boolean published) {
        return pageResults(current, size, eventId, sportItemId, null, userId, published, null);
    }

    @Override
    public IPage<CompetitionResult> pageResults(Integer current, Integer size, Long eventId, Long sportItemId,
                                                List<Long> sportItemIds, Long userId, Boolean published, String keyword) {
        Page<CompetitionResult> page = new Page<>(current, size);
        List<Long> validItemIds = sportItemIds == null ? List.of() : sportItemIds.stream()
                .filter(id -> id != null && id > 0)
                .distinct()
                .toList();

        LambdaQueryWrapper<CompetitionResult> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(eventId != null, CompetitionResult::getEventId, eventId)
                .eq(sportItemId != null && validItemIds.isEmpty(), CompetitionResult::getSportItemId, sportItemId)
                .in(!validItemIds.isEmpty(), CompetitionResult::getSportItemId, validItemIds)
                .eq(userId != null, CompetitionResult::getUserId, userId)
                .eq(published != null, CompetitionResult::getPublished, published)
                .orderByAsc(CompetitionResult::getRanking).orderByAsc(CompetitionResult::getId);
        if (StringUtils.hasText(keyword)) {
            String escaped = keyword.trim()
                    .replace("!", "!!")
                    .replace("%", "!%")
                    .replace("_", "!_");
            String pattern = "%" + escaped + "%";
            wrapper.and(q -> q
                    .apply("EXISTS (SELECT 1 FROM sys_user u WHERE u.id = result.user_id AND (u.real_name LIKE {0} ESCAPE '!' OR u.student_no LIKE {0} ESCAPE '!' OR u.department LIKE {0} ESCAPE '!'))", pattern)
                    .or().apply("EXISTS (SELECT 1 FROM registration r WHERE r.id = result.registration_id AND (r.team_name LIKE {0} ESCAPE '!' OR r.college LIKE {0} ESCAPE '!'))", pattern)
                    .or().apply("EXISTS (SELECT 1 FROM sport_item si WHERE si.id = result.sport_item_id AND si.item_name LIKE {0} ESCAPE '!')", pattern)
                    .or().apply("EXISTS (SELECT 1 FROM event ev WHERE ev.id = result.event_id AND ev.event_name LIKE {0} ESCAPE '!')", pattern));
        }
        eventAccess.restrict(wrapper, CompetitionResult::getEventId);
        if (!restrictTeacherResultScope(wrapper)) {
            return new Page<CompetitionResult>(current, size).setRecords(List.of()).setTotal(0);
        }

        return this.page(page, wrapper);
    }

    @Override
    public IPage<CompetitionResultVO> pageResultsVO(Integer current, Integer size, Long eventId, Long sportItemId,
                                                    Long userId, Boolean published) {
        return pageResultsVO(current, size, eventId, sportItemId, null, userId, published, null);
    }

    @Override
    public IPage<CompetitionResultVO> pageResultsVO(Integer current, Integer size, Long eventId, Long sportItemId,
                                                    List<Long> sportItemIds, Long userId, Boolean published, String keyword) {
        IPage<CompetitionResult> resultPage = pageResults(current, size, eventId, sportItemId, sportItemIds, userId, published, keyword);
        return convertToVOPage(resultPage);
    }

    @Override
    public List<PublishedResultVO.Project> listPublishedProjects() {
        return baseMapper.listPublishedProjects();
    }

    @Override
    public IPage<PublishedResultVO> pagePublishedResults(int current, int size, Long eventId,
                                                        Long sportItemId, Long viewerId) {
        return baseMapper.pageLeaderboard(new Page<>(current, size), eventId, sportItemId, viewerId, false);
    }

    @Override
    @Transactional(readOnly = true)
    public PublishedResultVO.Preview previewPublication(int current, int size, Long eventId, Long sportItemId) {
        eventAccess.requireVisible(eventId);

        requireProject(eventId, sportItemId);
        IPage<PublishedResultVO> leaderboard =
                baseMapper.pageLeaderboard(new Page<>(current, size), eventId, sportItemId, null, true);
        long publishedCount = leaderboard.getTotal() == 0 ? 0
                : count(projectResults(eventId, sportItemId).eq(CompetitionResult::getPublished, true));
        return new PublishedResultVO.Preview(publishedCount, PageResult.of(leaderboard));
    }

    @Override
    public List<CompetitionResult> getRankingByEventAndItem(Long eventId, Long sportItemId) {
        eventAccess.requireVisible(eventId);

        LambdaQueryWrapper<CompetitionResult> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(CompetitionResult::getEventId, eventId)
                .eq(CompetitionResult::getSportItemId, sportItemId)
                .orderByAsc(CompetitionResult::getRanking);

        return this.list(wrapper);
    }

    @Override
    public List<CompetitionResult> getMyResults(Long userId) {
        LambdaQueryWrapper<CompetitionResult> wrapper = new LambdaQueryWrapper<>();
        wrapper.and(query -> query.eq(CompetitionResult::getUserId, userId).or().apply(
                "EXISTS (SELECT 1 FROM registration_member rm WHERE rm.registration_id=result.registration_id AND rm.user_id={0})",
                userId))
                .eq(CompetitionResult::getPublished, true)
                .orderByDesc(CompetitionResult::getCreateTime);

        eventAccess.restrict(wrapper, CompetitionResult::getEventId);
        return this.list(wrapper);
    }

    @Override
    public List<CompetitionResultVO> getMyResultsVO(Long userId) {
        List<CompetitionResult> results = getMyResults(userId);
        return convertToVOList(results);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void batchSaveResults(List<CompetitionResult> results) {
        results.stream().sorted(Comparator.comparing(CompetitionResult::getEventId,
                Comparator.nullsLast(Comparator.naturalOrder()))).forEach(this::saveResult);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void saveResult(CompetitionResult result) {
        validateResult(result, null);
        result.setId(null);
        result.setRecorderId(SecurityUtils.getUserId());
        result.setPublished(false);
        result.setRanking(null);
        this.save(result);
        refreshResultGroup(result);
        audit(result.getId(), "CREATE", null, this.getById(result.getId()));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateResult(CompetitionResult result) {
        CompetitionResult old = lockExisting(result.getId());
        if (!Objects.equals(old.getEventId(), result.getEventId())
                || !Objects.equals(old.getSportItemId(), result.getSportItemId())
                || !Objects.equals(old.getUserId(), result.getUserId())) {
            throw new BusinessException("修改成绩时不能更换赛事、项目或选手");
        }
        if (result.getResultStatus() == null) {
            result.setResultStatus(old.getResultStatus());
        }
        validateResult(result, old.getId());
        result.setRecorderId(old.getRecorderId());
        result.setPublished(false);
        result.setRanking(old.getRanking());
        this.updateById(result);
        refreshResultGroup(result);
        audit(result.getId(), "UPDATE", old, this.getById(result.getId()));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteResult(Long id) {
        if (!SecurityUtils.isTeacher()) {
            throw new BusinessException(ResultCode.FORBIDDEN.getCode(), "仅体育项目负责人可删除未发布的成绩");
        }
        CompetitionResult old = lockExisting(id);
        if (Boolean.TRUE.equals(old.getPublished())) {
            throw new BusinessException("已发布的成绩请先撤回发布后再删除");
        }
        this.update(new LambdaUpdateWrapper<CompetitionResult>().eq(CompetitionResult::getId, id)
                .set(CompetitionResult::getRegistrationId, null));
        this.removeById(id);
        refreshResultGroup(old);
        audit(id, "DELETE", old, null);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void recalculateRanking(Long eventId, Long sportItemId) {
        if (eventId == null || sportItemId == null) {
            return;
        }
        SportItem item = sportItemService.getById(sportItemId);
        if (item == null) {
            return;
        }
        List<CompetitionResult> results = this.list(new LambdaQueryWrapper<CompetitionResult>()
                .eq(CompetitionResult::getEventId, eventId)
                .eq(CompetitionResult::getSportItemId, sportItemId));
        if (results.isEmpty()) {
            return;
        }

        for (CompetitionResult row : results) {
            if (!"NORMAL".equals(row.getResultStatus())) {
                this.update(new LambdaUpdateWrapper<CompetitionResult>().eq(CompetitionResult::getId, row.getId())
                        .set(CompetitionResult::getRanking, null).set(CompetitionResult::getPoints, 0));
            }
        }
        results = results.stream().filter(row -> "NORMAL".equals(row.getResultStatus())).collect(Collectors.toList());
        String type = item.getScoreType();
        boolean winLoss = "WIN_LOSS".equalsIgnoreCase(type);
        boolean asc = "TIME".equalsIgnoreCase(type) || "ASC".equalsIgnoreCase(item.getSortRule());

        if (winLoss) {
            // 胜负类：先看胜负，再看得分/局数
            results.sort(Comparator
                    .comparingInt((CompetitionResult r) -> r.getIsWin() == null ? 0 : r.getIsWin())
                    .reversed()
                    .thenComparing(CompetitionResult::getScore,
                            Comparator.nullsLast(Comparator.reverseOrder())));
        } else if (asc) {
            results.sort(Comparator.comparing(CompetitionResult::getScore,
                    Comparator.nullsLast(Comparator.naturalOrder())));
        } else {
            results.sort(Comparator.comparing(CompetitionResult::getScore,
                    Comparator.nullsLast(Comparator.reverseOrder())));
        }

        int rank = 0;
        CompetitionResult prev = null;
        for (int i = 0; i < results.size(); i++) {
            CompetitionResult current = results.get(i);
            boolean tie = prev != null
                    && sameScore(prev.getScore(), current.getScore())
                    && (!winLoss || Objects.equals(prev.getIsWin(), current.getIsWin()));
            if (!tie) {
                rank = i + 1;
            }
            if (!Objects.equals(current.getRanking(), rank)) {
                current.setRanking(rank);
                this.updateById(current);
            }
            prev = current;
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public int syncFromMatches(Long eventId, Long sportItemId) {
        if (!SecurityUtils.isTeacher()) {
            throw new BusinessException(ResultCode.FORBIDDEN.getCode(), "仅限体育项目负责人汇总本项目成绩");
        }
        lockScoreEvent(eventId);
        SportItem item = requireProject(eventId, sportItemId);
        projectCoaches.requireAssigned(sportItemId);
        if (!item.needsMatch()) {
            throw new BusinessException("仅对抗类项目支持从对阵比分汇总成绩");
        }

        List<Map<String, Object>> finished = jdbcTemplate.queryForList("""
                SELECT player1_id, player2_id, score1, score2, winner_id
                FROM sport_match
                WHERE event_id=? AND sport_item_id=? AND status=3 AND is_deleted=0
                """, eventId, sportItemId);
        if (finished.isEmpty()) {
            throw new BusinessException("该项目暂无已结束的对阵比分可汇总");
        }

        Map<Long, int[]> stats = new HashMap<>(); // [wins, losses, draws, pointsFor, pointsAgainst]
        for (Map<String, Object> m : finished) {
            Long p1 = m.get("player1_id") == null ? null : ((Number) m.get("player1_id")).longValue();
            Long p2 = m.get("player2_id") == null ? null : ((Number) m.get("player2_id")).longValue();
            int s1 = m.get("score1") == null ? 0 : ((Number) m.get("score1")).intValue();
            int s2 = m.get("score2") == null ? 0 : ((Number) m.get("score2")).intValue();
            Long winner = m.get("winner_id") == null ? null : ((Number) m.get("winner_id")).longValue();
            if (p1 != null) {
                int[] st = stats.computeIfAbsent(p1, k -> new int[5]);
                st[3] += s1;
                st[4] += s2;
                if (Objects.equals(winner, p1)) st[0]++;
                else if (winner == null) st[2]++;
                else st[1]++;
            }
            if (p2 != null) {
                int[] st = stats.computeIfAbsent(p2, k -> new int[5]);
                st[3] += s2;
                st[4] += s1;
                if (Objects.equals(winner, p2)) st[0]++;
                else if (winner == null) st[2]++;
                else st[1]++;
            }
        }

        List<Registration> regs = registrationMapper.selectList(new LambdaQueryWrapper<Registration>()
                .eq(Registration::getEventId, eventId)
                .eq(Registration::getSportItemId, sportItemId)
                .eq(Registration::getStatus, 2));
        Map<Long, Registration> regByUser = regs.stream().collect(Collectors.toMap(Registration::getUserId, r -> r, (a, b) -> a));

        int synced = 0;
        for (Map.Entry<Long, int[]> entry : stats.entrySet()) {
            Long uid = entry.getKey();
            Registration reg = regByUser.get(uid);
            if (reg == null) continue;
            int[] st = entry.getValue();
            int wins = st[0], losses = st[1], draws = st[2], pf = st[3], pa = st[4];
            String summary = wins + "胜" + losses + "负" + (draws > 0 ? draws + "平" : "") + "（得" + pf + "失" + pa + "）";
            int pts = wins * 2 + draws;

            CompetitionResult existing = this.getOne(new LambdaQueryWrapper<CompetitionResult>()
                    .eq(CompetitionResult::getEventId, eventId)
                    .eq(CompetitionResult::getSportItemId, sportItemId)
                    .eq(CompetitionResult::getUserId, uid));
            if (existing == null) {
                CompetitionResult created = new CompetitionResult();
                created.setEventId(eventId);
                created.setSportItemId(sportItemId);
                created.setRegistrationId(reg.getId());
                created.setUserId(uid);
                created.setScore(BigDecimal.valueOf(wins));
                created.setResultStatus("NORMAL");
                created.setResultType(item.getScoreType());
                created.setScoreUnit(StringUtils.hasText(item.getScoreUnit()) ? item.getScoreUnit() : "胜");
                created.setScoreText(summary);
                created.setIsWin(wins > losses ? 1 : 0);
                created.setPoints(pts);
                created.setPublished(false);
                created.setRecorderId(SecurityUtils.getUserId());
                created.setRemark("由对阵比分自动汇总");
                this.save(created);
            } else {
                existing.setRegistrationId(reg.getId());
                existing.setScore(BigDecimal.valueOf(wins));
                existing.setResultStatus("NORMAL");
                existing.setResultType(item.getScoreType());
                if (!StringUtils.hasText(existing.getScoreUnit())) {
                    existing.setScoreUnit(StringUtils.hasText(item.getScoreUnit()) ? item.getScoreUnit() : "胜");
                }
                existing.setScoreText(summary);
                existing.setIsWin(wins > losses ? 1 : 0);
                existing.setPoints(pts);
                existing.setPublished(false);
                existing.setRemark("由对阵比分自动汇总");
                this.updateById(existing);
            }
            synced++;
        }
        setGroupVisibility(eventId, sportItemId, false);
        recalculateRanking(eventId, sportItemId);
        return synced;
    }

    private CompetitionResult lockExisting(Long id) {
        CompetitionResult existing = this.getById(id);
        if (existing == null) {
            throw new BusinessException(ResultCode.NOT_FOUND);
        }
        lockScoreEvent(existing.getEventId());
        projectCoaches.requireAssigned(existing.getSportItemId());
        CompetitionResult current = this.getOne(new LambdaQueryWrapper<CompetitionResult>()
                .eq(CompetitionResult::getId, id).last("FOR UPDATE"));
        if (current == null) {
            throw new BusinessException(ResultCode.NOT_FOUND);
        }
        return current;
    }

    private void lockScoreEvent(Long eventId) {
        Event event = eventAccess.lock(eventId);
        eventAccess.requireVisible(event);
        // 赛事结束后，仍由本人负责且成绩尚未发布的项目，允许项目负责人继续补录并发布；已发布后只读
        if (event.getStatus() != EventAccess.ONGOING && event.getStatus() != EventAccess.ENDED) {
            throw new BusinessException("仅进行中或已结束但尚未归档的赛事允许录入、调整或发布成绩");
        }
    }

    private void validateResult(CompetitionResult result, Long oldId) {
        lockScoreEvent(result.getEventId());
        SportItem item = requireProject(result.getEventId(), result.getSportItemId());
        projectCoaches.requireAssigned(item.getId());
        Registration registration = registrationMapper.selectOne(new LambdaQueryWrapper<Registration>()
                .eq(Registration::getEventId, result.getEventId())
                .eq(Registration::getSportItemId, result.getSportItemId())
                .eq(Registration::getUserId, result.getUserId())
                .eq(Registration::getStatus, 2));
        if (registration == null) {
            throw new BusinessException("参赛者须有该项目的已通过报名");
        }
        if (this.count(new LambdaQueryWrapper<CompetitionResult>()
                .eq(CompetitionResult::getEventId, result.getEventId())
                .eq(CompetitionResult::getSportItemId, result.getSportItemId())
                .eq(CompetitionResult::getUserId, result.getUserId())
                .ne(oldId != null, CompetitionResult::getId, oldId)) > 0) {
            throw new BusinessException("该选手已有成绩，请在成绩列表中编辑");
        }
        if (result.getResultStatus() == null) {
            result.setResultStatus("NORMAL");
        }
        if (!List.of("NORMAL", "DNS", "DNF", "DSQ").contains(result.getResultStatus())) {
            throw new BusinessException("请选择有效的成绩状态");
        }
        boolean normal = "NORMAL".equals(result.getResultStatus());
        BigDecimal score = result.getScore();
        if (normal && (score == null || score.signum() < 0
                || score.compareTo(new BigDecimal("99999999.99")) > 0 || score.stripTrailingZeros().scale() > 2)) {
            throw new BusinessException("请输入有效成绩，最多保留两位小数");
        }
        if (!normal) {
            result.setScore(null);
            result.setRanking(null);
            result.setPoints(0);
            result.setIsWin(null);
        } else if ("WIN_LOSS".equals(item.getScoreType())
                && !List.of(0, 1).contains(result.getIsWin() == null ? -1 : result.getIsWin())) {
            throw new BusinessException("胜负项目请选择胜或负");
        }
        if (result.getScheduleId() != null) {
            Schedule schedule = scheduleMapper.selectById(result.getScheduleId());
            if (schedule == null || !Objects.equals(schedule.getEventId(), result.getEventId())
                    || !Objects.equals(schedule.getSportItemId(), result.getSportItemId())
                    || Integer.valueOf(4).equals(schedule.getStatus())
                    || !Boolean.TRUE.equals(schedule.getPublished())) {
                throw new BusinessException("关联赛程须属于该赛事项目且已发布");
            }
        }
        result.setRegistrationId(registration.getId());
        result.setResultType(item.getScoreType());
        if (!StringUtils.hasText(result.getScoreUnit())) {
            result.setScoreUnit(item.getScoreUnit());
        }
    }

    private void refreshResultGroup(CompetitionResult result) {
        setGroupVisibility(result.getEventId(), result.getSportItemId(), false);
        recalculateRanking(result.getEventId(), result.getSportItemId());
    }

    private void setGroupVisibility(Long eventId, Long itemId, boolean published) {
        if (!published) {
            jdbcTemplate.update("""
                    UPDATE school_record sc JOIN result r ON r.id = sc.result_id
                    SET sc.status = 'NEEDS_REVIEW', sc.reviewed_by = NULL, sc.reviewed_at = NULL
                    WHERE r.event_id = ? AND r.sport_item_id = ? AND sc.status = 'APPROVED'
                    """, eventId, itemId);
        }
        this.update(new LambdaUpdateWrapper<CompetitionResult>().eq(CompetitionResult::getEventId, eventId)
                .eq(CompetitionResult::getSportItemId, itemId).set(CompetitionResult::getPublished, published));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void changePublication(Long id, boolean published) {
        if (SecurityUtils.isEventOrganizer() && published) {
            throw new BusinessException(ResultCode.FORBIDDEN.getCode(), "成绩发布请由体育项目负责人操作，赛事组织者仅支持撤回已发布成绩");
        }
        CompetitionResult result = lockExisting(id);
        applyPublication(result, published);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void changeProjectPublication(Long eventId, Long sportItemId, boolean published) {
        if (SecurityUtils.isEventOrganizer() && published) {
            throw new BusinessException(ResultCode.FORBIDDEN.getCode(), "成绩发布请由体育项目负责人操作，赛事组织者仅支持撤回已发布成绩");
        }
        lockScoreEvent(eventId);
        requireProject(eventId, sportItemId);
        projectCoaches.requireAssigned(sportItemId);
        CompetitionResult result = getOne(projectResults(eventId, sportItemId)
                .orderByAsc(CompetitionResult::getId).last("LIMIT 1"));
        if (result == null) {
            throw new BusinessException("该项目暂无可发布的成绩");
        }
        applyPublication(result, published);
    }

    private SportItem requireProject(Long eventId, Long sportItemId) {
        SportItem item = sportItemService.getById(sportItemId);
        if (item == null || !Objects.equals(item.getEventId(), eventId)) {
            throw new BusinessException("运动项目不属于该赛事");
        }
        return item;
    }

    private LambdaQueryWrapper<CompetitionResult> projectResults(Long eventId, Long sportItemId) {
        return new LambdaQueryWrapper<CompetitionResult>().eq(CompetitionResult::getEventId, eventId)
                .eq(CompetitionResult::getSportItemId, sportItemId);
    }

    private void applyPublication(CompetitionResult result, boolean published) {
        setGroupVisibility(result.getEventId(), result.getSportItemId(), published);
        audit(result.getId(), published ? "PUBLISH" : "HIDE", result, this.getById(result.getId()));
    }

    private void audit(Long id, String operation, CompetitionResult before, CompetitionResult after) {
        jdbcTemplate.update("""
                INSERT INTO result_change_log (result_id, operator_id, operation, before_value, after_value)
                VALUES (?, ?, ?, ?, ?)
                """, id, SecurityUtils.getUserId(), operation, snapshot(before), snapshot(after));
    }

    private String snapshot(CompetitionResult result) {
        try {
            return result == null ? null : objectMapper.writeValueAsString(result);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("无法保存成绩变更记录", e);
        }
    }

    private boolean sameScore(BigDecimal a, BigDecimal b) {
        if (a == null || b == null) {
            return a == b;
        }
        return a.compareTo(b) == 0;
    }

    @Override
    public List<CompetitionResultVO> listResultsVO(Long eventId) {
        LambdaQueryWrapper<CompetitionResult> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(eventId != null, CompetitionResult::getEventId, eventId)
                .orderByAsc(CompetitionResult::getRanking)
                .orderByAsc(CompetitionResult::getId);
        eventAccess.restrict(wrapper, CompetitionResult::getEventId);
        if (!restrictTeacherResultScope(wrapper)) {
            return List.of();
        }

        return convertToVOList(this.list(wrapper));
    }

    private boolean restrictTeacherResultScope(LambdaQueryWrapper<CompetitionResult> wrapper) {
        if (!SecurityUtils.isTeacher()) {
            return true;
        }
        List<Long> allowedProjectIds = projectCoaches.managedOrHistoricalProjectIds(SecurityUtils.getUserId());
        if (allowedProjectIds.isEmpty()) {
            return false;
        }
        wrapper.in(CompetitionResult::getSportItemId, allowedProjectIds);
        return true;
    }

    private static final Pattern MM_SS_PATTERN = Pattern.compile("^(\\d+):(\\d{1,2}(?:\\.\\d{1,2})?)$");

    @Override
    @Transactional(readOnly = true)
    public ImportTemplate buildImportTemplate(Long eventId, Long sportItemId) {
        return buildImportTemplate(eventId, sportItemId, false);
    }

    @Override
    @Transactional(readOnly = true)
    public ImportTemplate buildImportTemplate(Long eventId, Long sportItemId, boolean blank) {
        if (sportItemId == null) {
            throw new BusinessException("请选择运动项目");
        }
        SportItem item = sportItemService.getById(sportItemId);
        if (item == null || (eventId != null && !Objects.equals(item.getEventId(), eventId))) {
            throw new BusinessException("运动项目不属于该赛事");
        }
        Long resolvedEventId = item.getEventId();
        eventAccess.requireVisible(resolvedEventId);
        projectCoaches.requireAssigned(sportItemId);

        Event event = eventService.getById(resolvedEventId);
        List<ProjectCoachAccess.Participant> participants = projectCoaches.participants(sportItemId);
        Map<Long, CompetitionResult> existingByUser = blank ? Map.of()
                : this.list(projectResults(resolvedEventId, sportItemId)).stream()
                .collect(Collectors.toMap(CompetitionResult::getUserId, r -> r, (a, b) -> a));

        boolean isTeam = "TEAM".equalsIgnoreCase(item.getParticipationMode());
        String scoreType = normalizeScoreType(item.getScoreType());
        String unit = StringUtils.hasText(item.getScoreUnit()) ? item.getScoreUnit().trim() : defaultScoreUnit(scoreType);

        List<List<String>> head = new ArrayList<>();
        if (isTeam) {
            head.add(List.of("队伍名称"));
            head.add(List.of("队长学号"));
            head.add(List.of("队长姓名"));
        } else {
            head.add(List.of("学号"));
            head.add(List.of("姓名"));
        }
        if ("WIN_LOSS".equals(scoreType)) {
            head.add(List.of("胜负（胜/负）"));
            head.add(List.of("得分/胜局（" + unit + "）"));
            head.add(List.of("比分说明（如2:1）"));
            head.add(List.of("成绩状态（正常/DNS/DNF/DSQ）"));
            head.add(List.of("积分"));
            head.add(List.of("备注"));
        } else {
            String scoreCol = switch (scoreType) {
                case "TIME" -> "用时（" + unit + "）";
                case "DISTANCE" -> "距离（" + unit + "）";
                default -> "得分/次数（" + unit + "）";
            };
            head.add(List.of(scoreCol));
            head.add(List.of("成绩状态（正常/DNS/DNF/DSQ）"));
            head.add(List.of("成绩说明"));
            head.add(List.of("积分"));
            head.add(List.of("备注"));
        }

        List<List<Object>> rows = new ArrayList<>();
        for (ProjectCoachAccess.Participant p : participants) {
            CompetitionResult existing = existingByUser.get(p.userId());
            List<Object> row = new ArrayList<>();
            if (isTeam) {
                row.add(blankIfNull(p.teamName()));
                row.add(blankIfNull(p.studentNo()));
                row.add(blankIfNull(p.realName()));
            } else {
                row.add(blankIfNull(p.studentNo()));
                row.add(blankIfNull(p.realName()));
            }
            String statusStr = existing == null ? "" : formatResultStatusForTemplate(existing.getResultStatus());
            String scoreVal = existing != null && existing.getScore() != null
                    ? existing.getScore().stripTrailingZeros().toPlainString() : "";
            String scoreText = existing == null ? "" : blankIfNull(existing.getScoreText());
            Object pointsVal = existing != null && existing.getPoints() != null ? existing.getPoints() : "";
            String remarkVal = existing == null ? "" : blankIfNull(existing.getRemark());
            if ("WIN_LOSS".equals(scoreType)) {
                String winLossVal = existing != null && existing.getIsWin() != null
                        ? (existing.getIsWin() == 1 ? "胜" : "负") : "";
                row.add(winLossVal);
                row.add(scoreVal);
                row.add(scoreText);
                row.add(statusStr);
                row.add(pointsVal);
                row.add(remarkVal);
            } else {
                row.add(scoreVal);
                row.add(statusStr);
                row.add(scoreText);
                row.add(pointsVal);
                row.add(remarkVal);
            }
            rows.add(row);
        }

        String eventTitle = event != null && StringUtils.hasText(event.getName()) ? event.getName() : "赛事";
        String rawName = eventTitle + "-" + item.getName() + "-成绩导入模板";
        String safeFileName = rawName.replaceAll("[\\\\/:*?\"<>|]", "_") + ".xlsx";
        return new ImportTemplate(safeFileName, "成绩导入", head, rows);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> importResults(Long eventId, MultipartFile file) {
        return importResults(eventId, null, file);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> importResults(Long eventId, Long sportItemId, MultipartFile file) {
        if (eventId == null) {
            throw new BusinessException("请选择赛事");
        }
        lockScoreEvent(eventId);
        if (file == null || file.isEmpty()) {
            throw new BusinessException("请选择 Excel 文件");
        }
        if (sportItemId != null) {
            return importProjectResults(eventId, sportItemId, file);
        }

        List<ResultImportRow> rows;
        try {
            rows = EasyExcel.read(file.getInputStream())
                    .head(ResultImportRow.class)
                    .sheet()
                    .doReadSync();
        } catch (Exception e) {
            throw new BusinessException("Excel 解析失败，请使用系统提供的模板");
        }

        int success = 0;
        int fail = 0;
        List<Map<String, Object>> errors = new ArrayList<>();


        for (int i = 0; i < rows.size(); i++) {
            ResultImportRow row = rows.get(i);
            int rowNo = i + 2;
            try {
                if (!StringUtils.hasText(row.getStudentNo())) {
                    throw new IllegalArgumentException("学号为空");
                }
                if (!StringUtils.hasText(row.getSportItemName())) {
                    throw new IllegalArgumentException("项目名称为空");
                }
                if (row.getScore() == null && (!StringUtils.hasText(row.getResultStatus()) || "NORMAL".equals(row.getResultStatus()))) {
                    throw new IllegalArgumentException("成绩为空");
                }

                List<SysUser> users = sysUserService.lambdaQuery()
                        .eq(SysUser::getStudentNo, row.getStudentNo().trim())
                        .list();
                if (users.isEmpty()) {
                    throw new IllegalArgumentException("学号不存在：" + row.getStudentNo());
                }
                SysUser user = users.get(0);

                List<SportItem> items = sportItemService.lambdaQuery()
                        .eq(SportItem::getEventId, eventId)
                        .eq(SportItem::getName, row.getSportItemName().trim())
                        .list();
                if (items.isEmpty()) {
                    throw new IllegalArgumentException("项目不存在：" + row.getSportItemName());
                }
                SportItem item = items.get(0);

                CompetitionResult result = new CompetitionResult();
                result.setEventId(eventId);
                result.setSportItemId(item.getId());
                result.setUserId(user.getId());
                result.setScore(row.getScore());
                result.setResultStatus(row.getResultStatus());
                result.setIsWin(row.getIsWin());
                result.setScoreText(row.getScoreText());
                result.setScoreUnit(StringUtils.hasText(row.getUnit()) ? row.getUnit() : item.getScoreUnit());
                result.setResultType(item.getScoreType());
                result.setRanking(row.getRanking());
                result.setPoints(row.getPoints() == null ? 0 : row.getPoints());
                result.setRemark(row.getRemark());
                saveResult(result);
                success++;
            } catch (Exception e) {
                fail++;
                Map<String, Object> error = new HashMap<>();
                error.put("row", rowNo);
                error.put("message", e instanceof IllegalArgumentException || e instanceof BusinessException
                        ? e.getMessage() : "该行数据保存失败");
                errors.add(error);
            }
        }

        Map<String, Object> summary = new HashMap<>();
        summary.put("total", rows.size());
        summary.put("success", success);
        summary.put("fail", fail);
        summary.put("errors", errors);
        return summary;
    }

    private Map<String, Object> importProjectResults(Long eventId, Long sportItemId, MultipartFile file) {
        SportItem item = requireProject(eventId, sportItemId);
        projectCoaches.requireAssigned(sportItemId);

        List<Map<Integer, String>> rawRows = new ArrayList<>();
        try {
            EasyExcel.read(file.getInputStream(), new AnalysisEventListener<Map<Integer, String>>() {
                @Override
                public void invoke(Map<Integer, String> data, AnalysisContext context) {
                    rawRows.add(data != null ? new HashMap<>(data) : Map.of());
                }

                @Override
                public void doAfterAllAnalysed(AnalysisContext context) {
                }
            }).headRowNumber(0).sheet().doRead();
        } catch (Exception e) {
            throw new BusinessException("Excel 解析失败，请下载并使用本项目导入模板");
        }

        if (rawRows.size() < 2) {
            throw new BusinessException("Excel 中没有可导入的成绩数据行");
        }

        Map<Integer, String> headerRow = rawRows.get(0);
        Integer studentNoCol = null;
        Integer teamNameCol = null;
        Integer nameCol = null;
        Integer winLossCol = null;
        Integer statusCol = null;
        Integer scoreTextCol = null;
        Integer pointsCol = null;
        Integer remarkCol = null;
        Integer scoreCol = null;

        for (Map.Entry<Integer, String> entry : headerRow.entrySet()) {
            String h = normalizeHeader(entry.getValue());
            if (!StringUtils.hasText(h)) continue;
            if (h.contains("学号")) {
                studentNoCol = entry.getKey();
            } else if (h.contains("队伍")) {
                teamNameCol = entry.getKey();
            } else if (h.contains("姓名")) {
                nameCol = entry.getKey();
            } else if (h.contains("胜负")) {
                winLossCol = entry.getKey();
            } else if (h.contains("状态")) {
                statusCol = entry.getKey();
            } else if (h.contains("说明") || h.contains("比分")) {
                scoreTextCol = entry.getKey();
            } else if (h.contains("积分")) {
                pointsCol = entry.getKey();
            } else if (h.contains("备注")) {
                remarkCol = entry.getKey();
            } else if (h.startsWith("用时") || h.startsWith("距离") || h.startsWith("得分") || h.startsWith("成绩")) {
                scoreCol = entry.getKey();
            }
        }

        String scoreType = normalizeScoreType(item.getScoreType());
        if (studentNoCol == null && teamNameCol == null) {
            throw new BusinessException("模板缺少学号或队伍名称列，请重新下载本项目模板");
        }
        if (scoreCol == null && !("WIN_LOSS".equals(scoreType) && winLossCol != null)) {
            throw new BusinessException("模板缺少成绩列，请重新下载本项目模板");
        }

        List<Registration> regs = registrationMapper.selectList(new LambdaQueryWrapper<Registration>()
                .eq(Registration::getEventId, eventId)
                .eq(Registration::getSportItemId, sportItemId)
                .eq(Registration::getStatus, 2));
        Set<Long> userIds = regs.stream().map(Registration::getUserId).filter(Objects::nonNull).collect(Collectors.toSet());
        Map<Long, SysUser> userById = userIds.isEmpty() ? Map.of()
                : sysUserService.listByIds(userIds).stream().collect(Collectors.toMap(SysUser::getId, u -> u));

        Map<String, Registration> regByStudentNo = new HashMap<>();
        Map<String, Registration> regByTeamName = new HashMap<>();
        for (Registration reg : regs) {
            SysUser u = userById.get(reg.getUserId());
            if (u != null && StringUtils.hasText(u.getStudentNo())) {
                regByStudentNo.put(u.getStudentNo().trim(), reg);
            }
            if (StringUtils.hasText(reg.getTeamName())) {
                regByTeamName.put(reg.getTeamName().trim(), reg);
            }
        }

        Map<Long, CompetitionResult> existingByUser = this.list(projectResults(eventId, sportItemId)).stream()
                .collect(Collectors.toMap(CompetitionResult::getUserId, r -> r, (a, b) -> a));

        boolean isTeam = "TEAM".equalsIgnoreCase(item.getParticipationMode());
        String unit = StringUtils.hasText(item.getScoreUnit()) ? item.getScoreUnit().trim() : defaultScoreUnit(scoreType);
        Long recorderId = SecurityUtils.getUserId();

        int created = 0;
        int updated = 0;
        int skipped = 0;
        int fail = 0;
        List<Map<String, Object>> errors = new ArrayList<>();

        for (int i = 1; i < rawRows.size(); i++) {
            Map<Integer, String> row = rawRows.get(i);
            int rowNo = i + 1;
            String studentNo = cell(row, studentNoCol);
            String teamName = cell(row, teamNameCol);
            String name = cell(row, nameCol);
            String scoreStr = cell(row, scoreCol);
            String winLossStr = cell(row, winLossCol);
            String statusStr = cell(row, statusCol);
            String scoreText = cell(row, scoreTextCol);
            String pointsStr = cell(row, pointsCol);
            String remark = cell(row, remarkCol);

            if (!StringUtils.hasText(scoreStr) && !StringUtils.hasText(winLossStr)
                    && !StringUtils.hasText(statusStr) && !StringUtils.hasText(scoreText)
                    && !StringUtils.hasText(pointsStr) && !StringUtils.hasText(remark)) {
                skipped++;
                continue;
            }

            try {
                Registration reg = null;
                if (StringUtils.hasText(studentNo)) {
                    reg = regByStudentNo.get(studentNo);
                }
                if (reg == null && isTeam && StringUtils.hasText(teamName)) {
                    reg = regByTeamName.get(teamName);
                }
                if (reg == null) {
                    String who = StringUtils.hasText(studentNo) ? "学号 " + studentNo
                            : (StringUtils.hasText(teamName) ? "队伍 " + teamName : "未知参赛者");
                    throw new IllegalArgumentException(who + " 未在本项目已通过审核的参赛名单中");
                }

                String resultStatus = parseResultStatus(statusStr);
                BigDecimal parsedScore = null;
                Integer isWin = null;
                String resolvedScoreText = StringUtils.hasText(scoreText) ? scoreText : null;
                int points = parsePoints(pointsStr);

                if ("NORMAL".equals(resultStatus)) {
                    if ("WIN_LOSS".equals(scoreType)) {
                        isWin = parseWinLoss(winLossStr);
                        if (StringUtils.hasText(scoreStr)) {
                            parsedScore = parseNumericScore(scoreStr);
                        } else {
                            parsedScore = BigDecimal.valueOf(isWin);
                        }
                    } else if ("TIME".equals(scoreType)) {
                        if (!StringUtils.hasText(scoreStr)) {
                            throw new IllegalArgumentException("计时项目用时不能为空");
                        }
                        if (isSecondsUnit(unit)) {
                            Matcher m = MM_SS_PATTERN.matcher(scoreStr);
                            if (m.matches()) {
                                long minutes = Long.parseLong(m.group(1));
                                BigDecimal seconds = new BigDecimal(m.group(2));
                                if (seconds.compareTo(BigDecimal.valueOf(60)) >= 0) {
                                    throw new IllegalArgumentException("分秒格式秒数须小于60：" + scoreStr);
                                }
                                parsedScore = BigDecimal.valueOf(minutes * 60L).add(seconds);
                                validateScoreRange(parsedScore);
                                if (!StringUtils.hasText(resolvedScoreText)) {
                                    resolvedScoreText = scoreStr;
                                }
                            } else {
                                parsedScore = parseNumericScore(scoreStr);
                            }
                        } else {
                            parsedScore = parseNumericScore(scoreStr);
                        }
                    } else {
                        if (!StringUtils.hasText(scoreStr)) {
                            throw new IllegalArgumentException("成绩不能为空");
                        }
                        parsedScore = parseNumericScore(scoreStr);
                    }
                } else {
                    points = 0;
                }

                CompetitionResult existing = existingByUser.get(reg.getUserId());
                if (existing != null) {
                    CompetitionResult before = new CompetitionResult();
                    BeanUtils.copyProperties(existing, before);
                    existing.setRegistrationId(reg.getId());
                    existing.setResultStatus(resultStatus);
                    existing.setScore(parsedScore);
                    existing.setIsWin(isWin);
                    existing.setScoreText(resolvedScoreText);
                    existing.setPoints(points);
                    existing.setRemark(StringUtils.hasText(remark) ? remark : null);
                    existing.setResultType(item.getScoreType());
                    if (!StringUtils.hasText(existing.getScoreUnit())) {
                        existing.setScoreUnit(unit);
                    }
                    existing.setPublished(false);
                    existing.setRecorderId(recorderId);
                    if (!"NORMAL".equals(resultStatus)) {
                        existing.setRanking(null);
                    }
                    this.updateById(existing);
                    audit(existing.getId(), "UPDATE", before, this.getById(existing.getId()));
                    updated++;
                } else {
                    CompetitionResult createdRow = new CompetitionResult();
                    createdRow.setEventId(eventId);
                    createdRow.setSportItemId(sportItemId);
                    createdRow.setRegistrationId(reg.getId());
                    createdRow.setUserId(reg.getUserId());
                    createdRow.setResultStatus(resultStatus);
                    createdRow.setScore(parsedScore);
                    createdRow.setIsWin(isWin);
                    createdRow.setScoreText(resolvedScoreText);
                    createdRow.setScoreUnit(unit);
                    createdRow.setResultType(item.getScoreType());
                    createdRow.setPoints(points);
                    createdRow.setRemark(StringUtils.hasText(remark) ? remark : null);
                    createdRow.setPublished(false);
                    createdRow.setRecorderId(recorderId);
                    this.save(createdRow);
                    audit(createdRow.getId(), "CREATE", null, this.getById(createdRow.getId()));
                    existingByUser.put(reg.getUserId(), createdRow);
                    created++;
                }
            } catch (Exception e) {
                fail++;
                Map<String, Object> error = new HashMap<>();
                error.put("row", rowNo);
                error.put("studentNo", StringUtils.hasText(studentNo) ? studentNo : teamName);
                error.put("name", StringUtils.hasText(name) ? name : teamName);
                error.put("message", e instanceof IllegalArgumentException || e instanceof BusinessException
                        ? e.getMessage() : "该行数据保存失败");
                errors.add(error);
            }
        }

        if (created + updated > 0) {
            setGroupVisibility(eventId, sportItemId, false);
            recalculateRanking(eventId, sportItemId);
        }

        Map<String, Object> summary = new HashMap<>();
        summary.put("total", rawRows.size() - 1);
        summary.put("success", created + updated);
        summary.put("created", created);
        summary.put("updated", updated);
        summary.put("skipped", skipped);
        summary.put("fail", fail);
        summary.put("errors", errors);
        return summary;
    }

    private String normalizeScoreType(String raw) {
        return StringUtils.hasText(raw) ? raw.trim().toUpperCase(Locale.ROOT) : "SCORE";
    }

    private String defaultScoreUnit(String scoreType) {
        return switch (scoreType) {
            case "TIME" -> "秒";
            case "DISTANCE" -> "米";
            default -> "分";
        };
    }

    private String formatResultStatusForTemplate(String status) {
        if (!StringUtils.hasText(status) || "NORMAL".equalsIgnoreCase(status)) {
            return "正常";
        }
        return status.trim().toUpperCase(Locale.ROOT);
    }

    private String blankIfNull(String value) {
        return value == null ? "" : value;
    }

    private String normalizeHeader(String raw) {
        if (!StringUtils.hasText(raw)) return "";
        return raw.replace("（", "(").replace("）", ")").replaceAll("\\s+", "").trim();
    }

    private String cell(Map<Integer, String> row, Integer col) {
        if (col == null || row == null) return "";
        String val = row.get(col);
        return val == null ? "" : val.trim();
    }

    private String parseResultStatus(String raw) {
        if (!StringUtils.hasText(raw)) return "NORMAL";
        String upper = raw.trim().toUpperCase(Locale.ROOT);
        return switch (upper) {
            case "正常", "NORMAL" -> "NORMAL";
            case "未出赛", "弃权", "DNS" -> "DNS";
            case "未完成", "DNF" -> "DNF";
            case "取消资格", "犯规", "DSQ" -> "DSQ";
            default -> throw new IllegalArgumentException("无效成绩状态：" + raw + "（支持 正常/DNS/DNF/DSQ）");
        };
    }

    private int parsePoints(String raw) {
        if (!StringUtils.hasText(raw)) return 0;
        try {
            int val = new BigDecimal(raw).intValueExact();
            if (val < 0 || val > 1000) {
                throw new IllegalArgumentException("积分须在 0 到 1000 之间");
            }
            return val;
        } catch (ArithmeticException | NumberFormatException e) {
            throw new IllegalArgumentException("积分格式无效：" + raw);
        }
    }

    private Integer parseWinLoss(String raw) {
        if (!StringUtils.hasText(raw)) {
            throw new IllegalArgumentException("胜负项目请填写 胜 或 负");
        }
        return switch (raw.trim().toUpperCase(Locale.ROOT)) {
            case "胜", "赢", "1", "W", "WIN" -> 1;
            case "负", "输", "败", "0", "L", "LOSS" -> 0;
            default -> throw new IllegalArgumentException("胜负格式无效：" + raw + "（请填写 胜 或 负）");
        };
    }

    private boolean isSecondsUnit(String unit) {
        return !StringUtils.hasText(unit) || "秒".equals(unit) || "S".equalsIgnoreCase(unit);
    }

    private BigDecimal parseNumericScore(String raw) {
        try {
            BigDecimal val = new BigDecimal(raw);
            validateScoreRange(val);
            return val;
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("成绩数值格式无效：" + raw);
        }
    }

    private void validateScoreRange(BigDecimal score) {
        if (score == null || score.signum() < 0
                || score.compareTo(new BigDecimal("99999999.99")) > 0
                || score.stripTrailingZeros().scale() > 2) {
            throw new IllegalArgumentException("请输入有效成绩（非负数，最多保留两位小数）");
        }
    }

    @Override
    public Map<String, Object> getMyStatistics(Long userId) {
        List<CompetitionResult> results = getMyResults(userId);
        Map<String, Object> stats = new HashMap<>();
        stats.put("totalEvents", results.stream()
                .map(CompetitionResult::getEventId)
                .filter(Objects::nonNull)
                .distinct()
                .count());
        stats.put("goldMedals", results.stream().filter(r -> Integer.valueOf(1).equals(r.getRanking())).count());
        stats.put("silverMedals", results.stream().filter(r -> Integer.valueOf(2).equals(r.getRanking())).count());
        stats.put("bronzeMedals", results.stream().filter(r -> Integer.valueOf(3).equals(r.getRanking())).count());
        return stats;
    }

    /**
     * 批量转换为VO（优化N+1查询）
     */
    private IPage<CompetitionResultVO> convertToVOPage(IPage<CompetitionResult> page) {
        List<CompetitionResult> records = page.getRecords();
        List<CompetitionResultVO> voList = convertToVOList(records);
        
        Page<CompetitionResultVO> voPage = new Page<>(page.getCurrent(), page.getSize(), page.getTotal());
        voPage.setRecords(voList);
        return voPage;
    }

    /**
     * 批量转换为VO列表（优化N+1查询）
     */
    private List<CompetitionResultVO> convertToVOList(List<CompetitionResult> results) {
        if (results.isEmpty()) {
            return List.of();
        }

        // 收集所有需要查询的ID
        Set<Long> eventIds = results.stream().map(CompetitionResult::getEventId).collect(Collectors.toSet());
        Set<Long> sportItemIds = results.stream().map(CompetitionResult::getSportItemId).collect(Collectors.toSet());
        Set<Long> userIds = results.stream().map(CompetitionResult::getUserId).collect(Collectors.toSet());
        Set<Long> recorderIds = results.stream()
                .map(CompetitionResult::getRecorderId)
                .filter(id -> id != null)
                .collect(Collectors.toSet());
        userIds.addAll(recorderIds);

        // 批量查询关联数据
        Map<Long, Event> eventMap = eventService.listByIds(eventIds).stream()
                .collect(Collectors.toMap(Event::getId, e -> e));
        Map<Long, SportItem> sportItemMap = sportItemService.listByIds(sportItemIds).stream()
                .collect(Collectors.toMap(SportItem::getId, s -> s));
        Map<Long, SysUser> userMap = sysUserService.listByIds(userIds).stream()
                .collect(Collectors.toMap(SysUser::getId, u -> u));

        // 转换
        return results.stream().map(result -> {
            CompetitionResultVO vo = new CompetitionResultVO();
            BeanUtils.copyProperties(result, vo);

            Event event = eventMap.get(result.getEventId());
            if (event != null) {
                vo.setEventName(event.getName());
                vo.setEventStatus(event.getStatus());
            }

            SportItem sportItem = sportItemMap.get(result.getSportItemId());
            if (sportItem != null) {
                vo.setSportItemName(sportItem.getName());
            }

            SysUser user = userMap.get(result.getUserId());
            if (user != null) {
                vo.setUsername(user.getUsername());
                vo.setRealName(user.getRealName());
                vo.setStudentNo(user.getStudentNo());
                vo.setCollege(user.getCollege());
            }

            Registration registration = result.getRegistrationId() == null
                    ? null : registrationMapper.selectById(result.getRegistrationId());
            if (registration != null) {
                vo.setTeamName(registration.getTeamName());
                vo.setMemberNames(roster.members(registration.getId()).stream()
                        .map(com.sports.modules.registration.service.RegistrationRoster.Member::name).toList());
            }
            vo.setUnit(result.getScoreUnit());

            if (result.getRecorderId() != null) {
                SysUser recorder = userMap.get(result.getRecorderId());
                if (recorder != null) {
                    vo.setRecorderName(recorder.getRealName());
                }
            }

            return vo;
        }).collect(Collectors.toList());
    }
}
