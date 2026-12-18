package com.sports.modules.schedule.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.math.BigDecimal;

/**
 * 多方赛程单场成绩录入项
 */
@Data
public class ScheduleParticipantScoreDTO {

    @NotNull(message = "请选择参赛者")
    private Long userId;

    private BigDecimal score;

    @Size(max = 100, message = "成绩说明最多100个字符")
    private String scoreText;

    private String resultStatus = "NORMAL";

    @Size(max = 255, message = "备注最多255个字符")
    private String remark;
}
