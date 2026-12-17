package com.sports.modules.news.controller;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.sports.common.exception.BusinessException;
import com.sports.common.result.Result;
import com.sports.common.result.ResultCode;
import com.sports.modules.news.entity.News;
import com.sports.modules.news.service.NewsService;
import com.sports.modules.news.vo.NewsVO;
import com.sports.security.util.SecurityUtils;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

/**
 * 新闻/公告 Controller
 *
 * @author sports
 */
@Tag(name = "新闻公告管理", description = "新闻公告的增删改查")
@RestController
@RequestMapping("/api/news")
@RequiredArgsConstructor
public class NewsController {

    private final NewsService newsService;

    @Operation(summary = "分页查询新闻")
    @GetMapping
    public Result<IPage<NewsVO>> pageNews(
            @RequestParam(defaultValue = "1") Integer current,
            @RequestParam(defaultValue = "10") Integer size,
            @RequestParam(required = false) String title,
            @RequestParam(required = false) String type,
            @RequestParam(required = false) Integer status) {
        // A null status means all statuses for administrators; avoid unboxing it to an int.
        if (!SecurityUtils.isStaff()) {
            status = 1;
        }
        return Result.success(newsService.pageNewsVO(current, size, title, type, status));
    }

    @Operation(summary = "获取新闻详情")
    @GetMapping("/{id}")
    public Result<News> getById(@PathVariable Long id) {
        News news = newsService.getById(id);
        if (news == null || (!SecurityUtils.isStaff()
                && (!Integer.valueOf(1).equals(news.getStatus()) || news.getPublishTime() == null
                || news.getPublishTime().isAfter(java.time.LocalDateTime.now(java.time.ZoneId.of("Asia/Shanghai")).withNano(0))))) {
            throw new BusinessException(ResultCode.NOT_FOUND);
        }
        // 增加浏览次数
        newsService.incrementViewCount(id);
        return Result.success(news);
    }

    @Operation(summary = "创建新闻")
    @PostMapping
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'EVENT_ADMIN')")
    public Result<Long> create(@Valid @RequestBody News news,
                               @RequestParam(defaultValue = "false") boolean publish) {
        return Result.success(newsService.saveNews(null, news, publish));
    }

    @Operation(summary = "更新新闻")
    @PutMapping("/{id}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'EVENT_ADMIN')")
    public Result<Void> update(@PathVariable Long id, @Valid @RequestBody News news,
                               @RequestParam(defaultValue = "false") boolean publish) {
        newsService.saveNews(id, news, publish);
        return Result.success();
    }

    @Operation(summary = "删除新闻")
    @DeleteMapping("/{id}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'EVENT_ADMIN')")
    public Result<Void> delete(@PathVariable Long id) {
        News existing = newsService.getById(id);
        if (existing == null) {
            throw new BusinessException(ResultCode.NOT_FOUND);
        }
        if (SecurityUtils.isSystemAdmin() && existing.getEventId() != null) {
            throw new BusinessException(ResultCode.FORBIDDEN.getCode(), "系统管理员仅管理平台系统公告，赛事资讯请由赛事组织者维护");
        }
        if (SecurityUtils.isEventOrganizer() && existing.getEventId() == null) {
            throw new BusinessException(ResultCode.FORBIDDEN.getCode(), "系统公告仅限系统管理员维护，赛事组织者仅可管理赛事资讯");
        }
        newsService.removeById(id);
        return Result.success();
    }

    @Operation(summary = "发布新闻")
    @PostMapping("/{id}/publish")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'EVENT_ADMIN')")
    public Result<Void> publish(@PathVariable Long id) {
        newsService.publish(id);
        return Result.success();
    }

    @Operation(summary = "下架新闻")
    @PostMapping("/{id}/offline")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'EVENT_ADMIN')")
    public Result<Void> offline(@PathVariable Long id) {
        newsService.offline(id);
        return Result.success();
    }
}
