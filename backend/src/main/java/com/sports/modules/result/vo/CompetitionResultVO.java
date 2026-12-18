package com.sports.modules.result.vo;

import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 比赛成绩 VO
 *
 * @author sports
 */
@Data
public class CompetitionResultVO {
    
    private Long id;

    private Boolean published;
    private String resultStatus;
    private String teamName;
    private java.util.List<String> memberNames;
    
    /**
     * 赛事ID
     */
    private Long eventId;
    
    /**
     * 赛事名称
     */
    private String eventName;

    /**
     * 赛事状态 (1-草稿 2-报名中 3-进行中 4-已结束 5-已取消)
     */
    private Integer eventStatus;
    
    /**
     * 运动项目ID
     */
    private Long sportItemId;
    
    /**
     * 运动项目名称
     */
    private String sportItemName;
    
    /**
     * 用户ID
     */
    private Long userId;
    
    /**
     * 用户名
     */
    private String username;
    
    /**
     * 真实姓名
     */
    private String realName;
    
    /**
     * 学号
     */
    private String studentNo;
    
    /**
     * 学院
     */
    private String college;
    
    /**
     * 成绩
     */
    private BigDecimal score;
    
    /**
     * 成绩单位
     */
    private String unit;

    /**
     * 成绩类型：TIME/DISTANCE/SCORE/WIN_LOSS
     */
    private String resultType;

    /**
     * 成绩文本/比分（如 3:1）
     */
    private String scoreText;

    /**
     * 胜负：1-胜 0-负
     */
    private Integer isWin;
    
    /**
     * 名次
     */
    private Integer ranking;
    
    /**
     * 积分
     */
    private Integer points;
    
    /**
     * 备注
     */
    private String remark;
    
    /**
     * 记录人ID
     */
    private Long recorderId;
    
    /**
     * 记录人姓名
     */
    private String recorderName;
    
    /**
     * 创建时间
     */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime createTime;

    /**
     * 记录时间（前端展示字段别名）
     */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    public LocalDateTime getRecordTime() {
        return createTime;
    }

    /**
     * 参赛者姓名（前端展示字段别名）
     */
    public String getUserName() {
        return teamName != null ? teamName : realName != null ? realName : username;
    }
}