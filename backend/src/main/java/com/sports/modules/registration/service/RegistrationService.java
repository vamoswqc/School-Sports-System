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

    /**
     * 获取我的报名列表
     */
    List<RegistrationVO> getMyRegistrations();

    void reviewBatch(List<Long> ids, String status, String reason);

    List<RegistrationVO> exportRegistrations(Long eventId, Long sportItemId, String status);

    /**
     * 检查是否已报名
     */
    boolean hasRegistered(Long eventId, Long sportItemId, Long userId);
}
