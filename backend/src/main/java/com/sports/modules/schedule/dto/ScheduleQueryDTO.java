package com.sports.modules.schedule.dto;

import lombok.Data;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDate;
import java.util.List;

@Data
public class ScheduleQueryDTO {
    private Integer current = 1;
    private Integer size = 10;
    private Long eventId;
    private Long sportItemId;
    private List<Long> sportItemIds;
    private String matchDate;
    private String location;

    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
    private LocalDate fromDate;

    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
    private LocalDate toDate;

    private boolean latestFirst;

    private boolean onlyMine;
}
