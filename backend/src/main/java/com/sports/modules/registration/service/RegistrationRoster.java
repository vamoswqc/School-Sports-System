package com.sports.modules.registration.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.sports.common.exception.BusinessException;
import com.sports.modules.registration.dto.RegistrationDTO;
import com.sports.modules.registration.entity.Registration;
import com.sports.modules.sportitem.entity.SportItem;
import com.sports.modules.system.entity.SysUser;
import com.sports.modules.system.mapper.SysUserMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;

@Service
@RequiredArgsConstructor
public class RegistrationRoster {
    private final SysUserMapper userMapper;
    private final JdbcTemplate jdbc;

    public record Member(Long id, String name, String gender) {}

    public List<Long> validate(SportItem item, RegistrationDTO dto, SysUser captain, Long collegeId) {
        List<SysUser> users = new ArrayList<>();
        users.add(captain);
        List<String> numbers = dto.getMemberStudentNos() == null ? List.of() : dto.getMemberStudentNos();
        if ("TEAM".equals(item.getParticipationMode())) {
            if (!StringUtils.hasText(dto.getTeamName())) {
                throw new BusinessException("请填写队名");
            }
            for (String number : numbers) {
                if (!StringUtils.hasText(number)) {
                    throw new BusinessException("队员学号不能为空");
                }
                SysUser member = userMapper.selectOne(new LambdaQueryWrapper<SysUser>()
                        .eq(SysUser::getStudentNo, number.trim()));
                if (member == null) {
                    throw new BusinessException("队员学号不存在：" + number.trim());
                }
                users.add(member);
            }
            if (users.size() < item.getMinTeamSize() || users.size() > item.getMaxTeamSize()) {
                throw new BusinessException("每队须有" + item.getMinTeamSize() + "至"
                        + item.getMaxTeamSize() + "人（含本人）");
            }
        } else if (StringUtils.hasText(dto.getTeamName()) || !numbers.isEmpty()) {
            throw new BusinessException("个人项目不能提交团队名单");
        }
        List<Long> ids = new ArrayList<>();
        for (SysUser user : users) {
            if (user == null || !"STUDENT".equals(user.getRole()) || !Integer.valueOf(1).equals(user.getStatus())) {
                throw new BusinessException("参赛成员必须为正常状态的学生");
            }
            if (collegeId != null && !collegeId.equals(user.getCollegeId())) {
                throw new BusinessException("学院代表赛的参赛成员必须属于同一学院");
            }
            if (item.getGenderLimit() != null && item.getGenderLimit() != 0
                    && !Objects.equals(item.getGenderLimit(), user.getGender())) {
                throw new BusinessException("参赛成员不符合项目性别要求");
            }
            ids.add(user.getId());
        }
        if (new HashSet<>(ids).size() != ids.size()) {
            throw new BusinessException("队员不能重复，本人已自动计入名单");
        }
        for (Long id : ids) {
            Long occupied = jdbc.queryForObject("""
                    SELECT COUNT(*) FROM registration r
                    WHERE r.sport_item_id=? AND r.is_deleted=0 AND r.status IN (1,2)
                    AND (r.user_id=? OR EXISTS (SELECT 1 FROM registration_member rm
                        WHERE rm.registration_id=r.id AND rm.user_id=?))
                    """, Long.class, item.getId(), id, id);
            if (occupied != null && occupied > 0) {
                throw new BusinessException("成员已报名该项目，不能重复或跨队参赛");
            }
        }
        return ids;
    }

    public void save(Registration registration, List<Long> memberIds) {
        jdbc.update("DELETE FROM registration_member WHERE registration_id=?", registration.getId());
        for (Long id : memberIds) {
            jdbc.update("INSERT INTO registration_member (registration_id,sport_item_id,user_id) VALUES (?,?,?)",
                    registration.getId(), registration.getSportItemId(), id);
        }
    }

    public List<Member> members(Long registrationId) {
        return jdbc.query("""
                SELECT u.id, COALESCE(NULLIF(u.real_name,''),u.username) AS member_name, u.gender AS gender
                FROM registration_member rm JOIN sys_user u ON u.id=rm.user_id
                WHERE rm.registration_id=? ORDER BY u.id
                """, (rs, row) -> {
            int gender = rs.getInt("gender");
            return new Member(rs.getLong("id"), rs.getString("member_name"), gender == 1 ? "M" : gender == 2 ? "F" : null);
        }, registrationId);
    }

    public List<Long> participantIds(Registration registration) {
        List<Member> members = members(registration.getId());
        return members.isEmpty() ? List.of(registration.getUserId()) : members.stream().map(Member::id).toList();
    }

    public String entryName(Long itemId, Long captainId, String fallback) {
        List<String> names = jdbc.query("SELECT team_name FROM registration WHERE sport_item_id=? "
                + "AND user_id=? AND is_deleted=0 AND status=2 AND team_name IS NOT NULL",
                (rs, row) -> rs.getString(1), itemId, captainId);
        return names.isEmpty() ? fallback : names.get(0);
    }
}
