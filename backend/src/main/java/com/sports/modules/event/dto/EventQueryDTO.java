package com.sports.modules.event.dto;

import lombok.Data;
import java.time.LocalDate;
import org.springframework.format.annotation.DateTimeFormat;

/**
 * 赛事查询 DTO
 *
 * @author sports
 */
@Data
public class EventQueryDTO {

    /**
     * 当前页码
     */
    private Integer current = 1;

    /**
     * 每页大小
     */
    private Integer size = 10;

    /**
     * 赛事名称（模糊查询）
     */
    private String name;

    private String itemName;

    /**
     * 赛事类型
     */
    private String type;

    /**
     * 状态 (1-草稿 2-报名中 3-进行中 4-已结束 5-已取消)
     */
    private Integer status;

    /**
     * 细分阶段筛选（REGISTERING-报名中 PENDING_SCHEDULE-报名已截止待排程）
     */
    private String stage;

    /**
     * 年份
     */
    private Integer year;

    private Boolean openForRegistration;

    private Boolean onlyMine;

    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
    private LocalDate startFrom;

    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
    private LocalDate startTo;
}