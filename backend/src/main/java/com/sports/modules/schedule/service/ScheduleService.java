package com.sports.modules.schedule.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.service.IService;
import com.sports.modules.schedule.entity.Schedule;
import com.sports.modules.schedule.dto.ScheduleQueryDTO;
import com.sports.modules.schedule.vo.ScheduleVO;

/**
 * 赛程 Service
 *
 * @author sports
 */
public interface ScheduleService extends IService<Schedule> {

    /**
     * 分页查询赛程（带关联信息）
     */
    IPage<ScheduleVO> pageSchedulesVO(ScheduleQueryDTO query);

    Schedule getVisibleSchedule(Long id);

    /**
     * 开始比赛
     */
    void saveSchedule(Schedule schedule);

    void updateSchedule(Long id, Schedule schedule);

    void deleteSchedule(Long id);

    void changePublication(Long eventId, Long sportItemId, Long scheduleId, boolean published);

    void startMatch(Long id);

    /**
     * 完成比赛
     */
    void completeMatch(Long id);
}
