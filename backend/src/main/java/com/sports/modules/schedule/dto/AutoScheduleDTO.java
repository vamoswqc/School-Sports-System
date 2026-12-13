package com.sports.modules.schedule.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.time.LocalTime;

/**
 * 赛事组委会一键自动排赛程请求参数
 */
@Data
public class AutoScheduleDTO {

    @NotNull(message = "请选择赛事")
    private Long eventId;

    @Min(value = 20, message = "每场时长最少20分钟")
    @Max(value = 180, message = "每场时长最多180分钟")
    private Integer slotMinutes = 45;

    @Min(value = 0, message = "场间间隔不能小于0分钟")
    @Max(value = 60, message = "场间间隔最多60分钟")
    private Integer breakMinutes = 15;

    @JsonFormat(pattern = "HH:mm")
    private LocalTime dayStart = LocalTime.of(8, 30);

    @JsonFormat(pattern = "HH:mm")
    private LocalTime dayEnd = LocalTime.of(18, 0);

    /**
     * 是否覆盖未发布的草稿赛程（默认 true）
     */
    private Boolean overwriteDrafts = Boolean.TRUE;
}
