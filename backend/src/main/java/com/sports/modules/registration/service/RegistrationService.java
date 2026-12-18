package com.sports.modules.registration.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.service.IService;
import com.sports.modules.registration.dto.RegistrationDTO;
import com.sports.modules.registration.entity.Registration;
import com.sports.modules.registration.vo.RegistrationVO;

import java.util.List;

/**
 * 报名 Service
 *
 * @author sports
 */
public interface RegistrationService extends IService<Registration> {

    RegistrationVO.ProjectSummary summarizeProject(Long eventId, Long sportItemId);

    default RegistrationVO.ProjectSummary summarizeProject(Long eventId, Long sportItemId, String scope) {
        return summarizeProject(eventId, sportItemId);
    }

    /**
     * 学生报名
     */
    Long register(RegistrationDTO dto);

    /**
     * 取消报名
     */
    void cancelRegistration(Long id);

    /**
     * 审核报名
     */
    void reviewRegistration(Long id, String status, String remark);

    /**
     * 分页查询报名列表
     */
    IPage<RegistrationVO> pageRegistrations(Integer current, Integer size, Long eventId, Long sportItemId, String status);

    default IPage<RegistrationVO> pageRegistrations(Integer current, Integer size, Long eventId, Long sportItemId, String status, String scope) {
        return pageRegistrations(current, size, eventId, sportItemId, status, scope, null);
    }

    default IPage<RegistrationVO> pageRegistrations(Integer current, Integer size, Long eventId, Long sportItemId, String status, String scope, String keyword) {
        return pageRegistrations(current, size, eventId, sportItemId, null, status, scope, keyword);
    }

    default IPage<RegistrationVO> pageRegistrations(Integer current, Integer size, Long eventId, Long sportItemId, List<Long> sportItemIds, String status, String scope, String keyword) {
        return pageRegistrations(current, size, eventId, sportItemId, status);
    }

    /**
     * 获取我的报名列表
     */
    List<RegistrationVO> getMyRegistrations();

    void reviewBatch(List<Long> ids, String status, String reason);

    List<RegistrationVO> exportRegistrations(Long eventId, Long sportItemId, String status);

    default List<RegistrationVO> exportRegistrations(Long eventId, Long sportItemId, String status, String scope) {
        return exportRegistrations(eventId, sportItemId, status);
    }

    /**
     * 检查是否已报名
     */
    boolean hasRegistered(Long eventId, Long sportItemId, Long userId);
}
