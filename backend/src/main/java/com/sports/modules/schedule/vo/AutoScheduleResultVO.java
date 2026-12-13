package com.sports.modules.schedule.vo;

import java.util.List;

/**
 * 一键自动排赛程执行结果
 */
public record AutoScheduleResultVO(
        int schedulesCreated,
        int matchesCreated,
        int scheduledItems,
        List<SkippedItem> skippedItems,
        List<String> warnings
) {
    public record SkippedItem(Long sportItemId, String sportItemName, String reason) {}
}
