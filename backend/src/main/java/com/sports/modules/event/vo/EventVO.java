package com.sports.modules.event.vo;

import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Data;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 赛事 VO
 *
 * @author sports
 */
@Data
public class EventVO {

    public record ProjectMatch(Long id, String name) {}

    public record PopularProject(Long eventId, String eventName, Long sportItemId, String name,
                                 LocalDate regEndDate, String participationMode, int currentParticipants) {}

    public record PreparationSummary(
            boolean registrationClosed,
            int activeItemCount,
            long pendingRegistrationCount,
            long approvedRegistrationCount,
            int scheduledItemCount,
            int totalScheduleCount,
            int publishedScheduleCount,
            int matchRequiredItemCount,
            int unpairedMatchSlotCount,
            boolean readyToStart
    ) {}

    /**
     * 赛事ID
     */
    private Long id;

    /**
     * 赛事名称
     */
    private String name;

    /**
     * 赛事描述
     */
    private String description;

    /**
     * 赛事类型
     */
    private String type;

    private String participationScope;

    private Boolean collegeRegistrationEligible;

    /**
     * 赛事类型名称
     */
    private String typeName;

    /**
     * 开始日期
     */
    @JsonFormat(pattern = "yyyy-MM-dd")
    private LocalDate startDate;

    /**
     * 结束日期
     */
    @JsonFormat(pattern = "yyyy-MM-dd")
    private LocalDate endDate;

    /**
     * 报名开始日期
     */
    @JsonFormat(pattern = "yyyy-MM-dd")
    private LocalDate regStartDate;

    /**
     * 报名截止日期
     */
    @JsonFormat(pattern = "yyyy-MM-dd")
    private LocalDate regEndDate;

    /**
     * 举办地点
     */
    private String location;

    /**
     * 主办单位
     */
    private String organizer;

    /**
     * 联系电话
     */
    private String contactPhone;

    /**
     * 封面图片URL
     */
    private String coverImage;

    /**
     * 状态 (1-草稿 2-报名中 3-进行中 4-已结束)
     */
    private Integer status;

    /**
     * 状态名称
     */
    private String statusName;

    /**
     * 报名人数
     */
    private Integer registrationCount;

    /**
     * 项目数量
     */
    private Integer sportItemCount;

    private List<ProjectMatch> matchingProjects;

    private PreparationSummary preparation;

    /**
     * 创建时间
     */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime createTime;
}
