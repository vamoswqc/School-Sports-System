package com.sports.modules.result.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.service.IService;
import com.sports.modules.result.entity.CompetitionResult;
import com.sports.modules.result.vo.CompetitionResultVO;
import com.sports.modules.result.vo.PublishedResultVO;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.Map;

/**
 * 比赛成绩 Service
 *
 * @author sports
 */
public interface CompetitionResultService extends IService<CompetitionResult> {

    record ImportTemplate(String fileName, String sheetName,
                          List<List<String>> head, List<List<Object>> rows) {}

    /**
     * 分页查询成绩
     */
    IPage<CompetitionResult> pageResults(Integer current, Integer size, Long eventId, Long sportItemId, Long userId, Boolean published);

    default IPage<CompetitionResult> pageResults(Integer current, Integer size, Long eventId, Long sportItemId, List<Long> sportItemIds, Long userId, Boolean published, String keyword) {
        return pageResults(current, size, eventId, sportItemId, userId, published);
    }

    /**
     * 分页查询成绩（返回VO）
     */
    IPage<CompetitionResultVO> pageResultsVO(Integer current, Integer size, Long eventId, Long sportItemId, Long userId, Boolean published);

    default IPage<CompetitionResultVO> pageResultsVO(Integer current, Integer size, Long eventId, Long sportItemId, List<Long> sportItemIds, Long userId, Boolean published, String keyword) {
        return pageResultsVO(current, size, eventId, sportItemId, userId, published);
    }

    /**
     * 根据赛事和项目获取成绩排名
     */
    List<CompetitionResult> getRankingByEventAndItem(Long eventId, Long sportItemId);

    /**
     * 获取我的成绩列表
     */
    List<CompetitionResult> getMyResults(Long userId);

    /**
     * 获取我的成绩列表（返回VO）
     */
    List<CompetitionResultVO> getMyResultsVO(Long userId);

    /**
     * 批量录入成绩
     */
    void batchSaveResults(List<CompetitionResult> results);

    /**
     * 录入单条成绩（自动带出项目成绩类型，并重算名次）
     */
    void saveResult(CompetitionResult result);

    /**
     * 修改成绩（并重算名次）
     */
    void updateResult(CompetitionResult result);

    /**
     * 删除成绩（并重算名次）
     */
    void deleteResult(Long id);

    void changePublication(Long id, boolean published);

    void changeProjectPublication(Long eventId, Long sportItemId, boolean published);

    PublishedResultVO.Preview previewPublication(int current, int size, Long eventId, Long sportItemId);

    List<PublishedResultVO.Project> listPublishedProjects();

    IPage<PublishedResultVO> pagePublishedResults(int current, int size, Long eventId, Long sportItemId, Long viewerId);

    /**
     * 按项目成绩类型与排序规则重算名次
     */
    void recalculateRanking(Long eventId, Long sportItemId);

    /**
     * 从已结束对阵比分汇总生成项目成绩
     */
    int syncFromMatches(Long eventId, Long sportItemId);

    /**
     * 查询某赛事全部成绩（含关联名称，用于导出）
     */
    List<CompetitionResultVO> listResultsVO(Long eventId);

    /**
     * 按项目生成成绩导入模板（预填已通过报名选手/队伍及对应计分列）
     */
    ImportTemplate buildImportTemplate(Long eventId, Long sportItemId);

    /** 按项目生成成绩导入模板；blank=true 时只保留名单，清空所有已有成绩 */
    ImportTemplate buildImportTemplate(Long eventId, Long sportItemId, boolean blank);

    /**
     * Excel 导入成绩
     *
     * @return 导入统计：total/success/fail/errors
     */
    Map<String, Object> importResults(Long eventId, MultipartFile file);

    /**
     * 按项目导入成绩 Excel（支持计时/计距/计分/胜负与团队项目）
     */
    Map<String, Object> importResults(Long eventId, Long sportItemId, MultipartFile file);

    /**
     * 我的成绩统计：参赛次数、金/银/铜牌数
     */
    Map<String, Object> getMyStatistics(Long userId);
}
