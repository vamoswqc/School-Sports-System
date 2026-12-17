package com.sports.modules.result.vo;

import com.sports.common.result.PageResult;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Data
public class PublishedResultVO {
    private Integer ranking;
    private String participantName;
    private BigDecimal score;
    private String unit;
    private String resultStatus;
    private Integer isWin;
    private boolean mine;

    public record Preview(long publishedCount, PageResult<PublishedResultVO> leaderboard) {}

    @Data
    public static class Project {
        private Long eventId;
        private String eventName;
        private Long sportItemId;
        private String sportItemName;
        private Long publishedCount;
        private BigDecimal bestScore;
        private String bestUnit;
        private LocalDate eventStartDate;
        private LocalDate eventEndDate;
        private LocalDateTime publishedAt;
    }
}
