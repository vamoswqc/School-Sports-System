package com.sports.modules.news.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.sports.common.exception.BusinessException;
import com.sports.common.result.ResultCode;
import com.sports.security.util.SecurityUtils;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.sports.modules.event.entity.Event;
import com.sports.modules.event.service.EventService;
import com.sports.modules.news.entity.News;
import com.sports.modules.news.mapper.NewsMapper;
import com.sports.modules.news.service.NewsService;
import com.sports.modules.news.vo.NewsVO;
import com.sports.modules.system.entity.SysUser;
import com.sports.modules.system.service.SysUserService;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.BeanUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.Map;

/**
 * 新闻/公告 Service 实现
 *
 * @author sports
 */
@Service
@RequiredArgsConstructor
public class NewsServiceImpl extends ServiceImpl<NewsMapper, News> implements NewsService {

    private final EventService eventService;
    private final SysUserService sysUserService;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long saveNews(Long id, News input, boolean publish) {
        if (!TYPE_NAMES.containsKey(java.util.Objects.toString(input.getType(), ""))) {
            throw new BusinessException("请选择新闻、公告或通知");
        }
        if (SecurityUtils.isSystemAdmin() && input.getEventId() != null) {
            throw new BusinessException(ResultCode.FORBIDDEN.getCode(), "系统管理员仅发布平台系统公告，赛事资讯请由赛事组织者发布");
        }
        if (SecurityUtils.isEventOrganizer() && input.getEventId() == null) {
            throw new BusinessException(ResultCode.FORBIDDEN.getCode(), "赛事组织者仅发布关联赛事的赛事资讯，平台系统公告请由系统管理员维护");
        }
        if (input.getEventId() != null && eventService.getById(input.getEventId()) == null) {
            throw new BusinessException("关联赛事不存在");
        }
        News news = id == null ? new News() : getOne(new LambdaQueryWrapper<News>()
                .eq(News::getId, id).last("FOR UPDATE"));
        if (news == null) throw new BusinessException(ResultCode.NOT_FOUND);
        if (SecurityUtils.isSystemAdmin() && news.getEventId() != null) {
            throw new BusinessException(ResultCode.FORBIDDEN.getCode(), "系统管理员仅管理平台系统公告，赛事资讯请由赛事组织者维护");
        }
        if (SecurityUtils.isEventOrganizer() && news.getEventId() == null) {
            throw new BusinessException(ResultCode.FORBIDDEN.getCode(), "系统公告仅限系统管理员维护，赛事组织者仅可管理赛事资讯");
        }
        news.setTitle(input.getTitle().trim());
        news.setType(input.getType());
        news.setContent(input.getContent());
        news.setEventId(input.getEventId());
        news.setIsTop(Integer.valueOf(1).equals(input.getIsTop()) ? 1 : 0);
        news.setPublishTime(input.getPublishTime());
        if (id == null) {
            news.setStatus(STATUS_DRAFT);
            news.setViewCount(0);
            news.setCreateBy(SecurityUtils.getUserId());
        }
        if (publish || Integer.valueOf(STATUS_PUBLISHED).equals(news.getStatus())) {
            if (news.getPublishTime() == null) news.setPublishTime(publicationNow());
        }
        if (publish) news.setStatus(STATUS_PUBLISHED);
        if (id == null) {
            save(news);
        } else {
            update(new LambdaUpdateWrapper<News>().eq(News::getId, id)
                    .set(News::getTitle, news.getTitle()).set(News::getType, news.getType())
                    .set(News::getContent, news.getContent()).set(News::getEventId, news.getEventId())
                    .set(News::getIsTop, news.getIsTop()).set(News::getPublishTime, news.getPublishTime())
                    .set(News::getStatus, news.getStatus()));
        }
        return news.getId();
    }

    // 状态常量: 0-草稿 1-已发布 2-已下架
    private static final Integer STATUS_DRAFT = 0;
    private static final Integer STATUS_PUBLISHED = 1;
    private static final Integer STATUS_OFFLINE = 2;

    // 类型名称映射
    private static final Map<String, String> TYPE_NAMES = Map.of(
            "ANNOUNCEMENT", "公告",
            "NEWS", "新闻",
            "NOTICE", "通知"
    );

    // 状态名称映射
    private static final Map<Integer, String> STATUS_NAMES = Map.of(
            0, "草稿",
            1, "已发布",
            2, "已下架"
    );

    @Override
    public IPage<NewsVO> pageNewsVO(Integer current, Integer size, String title, String type, Integer status) {
        IPage<News> newsPage = pageNews(current, size, title, type, status);
        return newsPage.convert(this::convertToVO);
    }

    private NewsVO convertToVO(News news) {
        NewsVO vo = new NewsVO();
        BeanUtils.copyProperties(news, vo);

        // 设置类型名称
        vo.setTypeName(TYPE_NAMES.getOrDefault(news.getType(), news.getType()));

        // 设置状态名称
        vo.setStatusName(STATUS_NAMES.getOrDefault(news.getStatus(), String.valueOf(news.getStatus())));

        // 获取赛事名称
        if (news.getEventId() != null) {
            Event event = eventService.getById(news.getEventId());
            if (event != null) {
                vo.setEventName(event.getName());
            }
        }

        // 获取作者名称
        if (news.getCreateBy() != null) {
            SysUser user = sysUserService.getById(news.getCreateBy());
            if (user != null) {
                vo.setAuthorName(user.getRealName() != null ? user.getRealName() : user.getUsername());
            }
        }

        return vo;
    }

    @Override
    public IPage<News> pageNews(Integer current, Integer size, String title, String type, Integer status) {
        Page<News> page = new Page<>(current, size);

        LambdaQueryWrapper<News> wrapper = new LambdaQueryWrapper<>();
        wrapper.like(StringUtils.hasText(title), News::getTitle, title)
                .eq(StringUtils.hasText(type), News::getType, type)
                .eq(status != null, News::getStatus, status)
                .orderByDesc(News::getIsTop)
                .orderByDesc(News::getPublishTime)
                .orderByDesc(News::getCreateTime);

        if (!SecurityUtils.isStaff()) {
            wrapper.le(News::getPublishTime, publicationNow());
        }
        wrapper.orderByDesc(News::getId);
        return this.page(page, wrapper);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void publish(Long id) {
        News news = this.getById(id);
        if (news == null) {
            throw new BusinessException(ResultCode.NOT_FOUND);
        }
        if (SecurityUtils.isSystemAdmin() && news.getEventId() != null) {
            throw new BusinessException(ResultCode.FORBIDDEN.getCode(), "系统管理员仅管理平台系统公告，赛事资讯请由赛事组织者维护");
        }
        if (SecurityUtils.isEventOrganizer() && news.getEventId() == null) {
            throw new BusinessException(ResultCode.FORBIDDEN.getCode(), "系统公告仅限系统管理员维护，赛事组织者仅可管理赛事资讯");
        }
        news.setStatus(STATUS_PUBLISHED);
        if (news.getPublishTime() == null || news.getPublishTime().isBefore(publicationNow())) {
            news.setPublishTime(publicationNow());
        }
        this.updateById(news);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void offline(Long id) {
        News news = this.getById(id);
        if (news == null) {
            throw new BusinessException(ResultCode.NOT_FOUND);
        }
        if (SecurityUtils.isSystemAdmin() && news.getEventId() != null) {
            throw new BusinessException(ResultCode.FORBIDDEN.getCode(), "系统管理员仅管理平台系统公告，赛事资讯请由赛事组织者维护");
        }
        if (SecurityUtils.isEventOrganizer() && news.getEventId() == null) {
            throw new BusinessException(ResultCode.FORBIDDEN.getCode(), "系统公告仅限系统管理员维护，赛事组织者仅可管理赛事资讯");
        }
        news.setStatus(STATUS_OFFLINE);
        this.updateById(news);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void incrementViewCount(Long id) {
        this.update(new LambdaUpdateWrapper<News>().eq(News::getId, id)
                .setSql("view_count=COALESCE(view_count,0)+1"));
    }

    private LocalDateTime publicationNow() {
        // DATETIME stores whole seconds. Avoid rounding an immediate publication into the future.
        return LocalDateTime.now(java.time.ZoneId.of("Asia/Shanghai")).withNano(0);
    }
}
