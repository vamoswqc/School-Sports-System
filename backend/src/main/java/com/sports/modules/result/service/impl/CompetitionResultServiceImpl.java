package com.sports.modules.result.service.impl;

import com.alibaba.excel.EasyExcel;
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
import java.util.Map;
import java.util.Objects;
import java.util.Set;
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
        Page<CompetitionResult> page = new Page<>(current, size);

        LambdaQueryWrapper<CompetitionResult> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(eventId != null, CompetitionResult::getEventId, eventId)
                .eq(sportItemId != null, CompetitionResult::getSportItemId, sportItemId)
                .eq(userId != null, CompetitionResult::getUserId, userId)
                .eq(published != null, CompetitionResult::getPublished, published)
                .orderByAsc(CompetitionResult::getRanking).orderByAsc(CompetitionResult::getId);
        eventAccess.restrict(wrapper, CompetitionResult::getEventId);
        projectCoaches.restrict(wrapper, CompetitionResult::getSportItemId);

        return this.page(page, wrapper);
    }

    @Override
    public IPage<CompetitionResultVO> pageResultsVO(Integer current, Integer size, Long eventId, Long sportItemId,
                                                    Long userId, Boolean published) {
        IPage<CompetitionResult> resultPage = pageResults(current, size, eventId, sportItemId, userId, published);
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
        projectCoaches.requireAssigned(sportItemId);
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
        projectCoaches.requireAssigned(sportItemId);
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
        CompetitionResult old = lockExisting(id);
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
        if (event.getStatus() != EventAccess.ONGOING && event.getStatus() != EventAccess.ENDED) {
            throw new BusinessException("赛事开始后才能录入或调整成绩");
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
                    || !Objects.equals(schedule.getSportItemId(), result.getSportItemId()) || schedule.getStatus() != 3) {
                throw new BusinessException("关联赛程须属于该赛事项目且已结束");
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
        CompetitionResult result = lockExisting(id);
        applyPublication(result, published);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void changeProjectPublication(Long eventId, Long sportItemId, boolean published) {
        lockScoreEvent(eventId);
        requireProject(eventId, sportItemId);
        projectCoaches.requireAssigned(sportItemId);
        CompetitionResult result = getOne(projectResults(eventId, sportItemId)
                .orderByAsc(CompetitionResult::getId).last("LIMIT 1"));
        if (result == null) {
            throw new BusinessException("该项目暂无可公示的成绩");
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
        projectCoaches.restrict(wrapper, CompetitionResult::getSportItemId);
        return convertToVOList(this.list(wrapper));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> importResults(Long eventId, MultipartFile file) {
        if (eventId == null) {
            throw new BusinessException("请选择赛事");
        }
        lockScoreEvent(eventId);
        if (file == null || file.isEmpty()) {
            throw new BusinessException("请选择 Excel 文件");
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
