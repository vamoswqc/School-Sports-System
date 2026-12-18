package com.sports.modules.match.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.service.IService;
import com.sports.modules.match.entity.SportMatch;
import com.sports.modules.match.vo.SportMatchVO;
import com.sports.modules.match.vo.PublishedMatchVO;

import java.util.List;

/**
 * 对阵 Service
 *
 * @author sports
 */
public interface SportMatchService extends IService<SportMatch> {

    /**
     * 分页查询对阵
     */
    IPage<SportMatchVO> pageMatches(Integer current, Integer size, Long eventId,
                                    Long sportItemId, Long scheduleId, Integer roundNo, Integer status, List<Long> sportItemIds, boolean onlyMine);

    /**
     * 新增对阵（自动判定胜者）
     */
    int generateMatches(Long scheduleId);
    List<com.sports.modules.match.dto.MatchRosterRow> importTemplate(Long scheduleId);
    List<ImportPair> previewImport(Long scheduleId, org.springframework.web.multipart.MultipartFile file);
    int importMatches(Long scheduleId, org.springframework.web.multipart.MultipartFile file);
    record ImportPair(String first, String second, String schedule, String time, String location) {}


    void changePublication(Long eventId, Long sportItemId, int roundNo, boolean published);

    List<PublishedMatchVO> publishedForSchedule(Long scheduleId);

    void saveMatch(SportMatch match);

    /**
     * 修改对阵（自动判定胜者）
     */
    void updateMatch(SportMatch match);

    /**
     * 删除对阵
     */
    void deleteMatch(Long id);
}
