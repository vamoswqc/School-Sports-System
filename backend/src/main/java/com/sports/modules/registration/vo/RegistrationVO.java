package com.sports.modules.registration.vo;

import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 报名 VO
 *
 * @author sports
 */
@Data
public class RegistrationVO {

    public record CollegeCount(String college, int pending, int approved) {}

    public record ProjectSummary(java.time.LocalDate deadline, int maxPerCollege, boolean team,
                                 int pending, int approved, java.util.List<CollegeCount> colleges) {}

    private boolean canReview;
    private Long id;
    private Long eventId;

    private Integer eventStatus;
    private String eventName;
    private String participationScope;
    private Long sportItemId;
    private String sportItemName;
    private Long userId;
    private String teamName;
    private String participationMode;
    private java.util.List<String> memberNames;
    private java.util.List<Long> memberIds;
    /** 报名人性别，M=男，F=女；用于报名中心人员标识。 */
    private String gender;
    /** 与 memberNames 同序的队员性别，M=男，F=女。 */
    private java.util.List<String> memberGenders;
    private Integer teamSize;
    private String username;
    private String realName;
    private String studentNo;
    private String college;
    private String phone;
    private String status;
    private String statusName;
    private Long reviewerId;
    private String reviewerName;
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime reviewTime;
    /**
     * 审核时间（前端展示字段别名）
     */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime auditTime;
    private String reviewRemark;
    /**
     * 审核意见（前端展示字段别名）
     */
    private String auditRemark;
    private String remark;
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime createTime;

    /**
     * 报名人姓名（前端展示字段别名）
     */
    public String getUserName() {
        return teamName != null ? teamName : realName != null ? realName : username;
    }
}
