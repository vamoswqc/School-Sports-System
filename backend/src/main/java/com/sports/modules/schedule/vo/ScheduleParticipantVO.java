package com.sports.modules.schedule.vo;

import java.math.BigDecimal;

/**
 * 多方赛程参赛名单与本场成绩视图
 */
public record ScheduleParticipantVO(
        Long id,
        Long scheduleId,
        Long userId,
        Long registrationId,
        String displayName,
        String studentNo,
        String teamName,
        String college,
        Integer laneNo,
        BigDecimal score,
        String scoreText,
        Integer ranking,
        String resultStatus,
        String remark
) {}
