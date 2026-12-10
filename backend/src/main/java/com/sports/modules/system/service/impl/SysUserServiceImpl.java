package com.sports.modules.system.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.sports.common.exception.BusinessException;
import com.sports.common.result.ResultCode;
import com.sports.modules.system.dto.UserDTO;
import com.sports.modules.system.dto.UserQueryDTO;
import com.sports.modules.system.entity.SysUser;
import com.sports.modules.system.mapper.SysUserMapper;
import com.sports.modules.system.service.SysUserService;
import com.sports.modules.system.service.CollegeDirectory;
import com.sports.modules.system.vo.UserVO;
import lombok.RequiredArgsConstructor;
import com.sports.security.util.SecurityUtils;
import org.springframework.beans.BeanUtils;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * 系统用户 Service 实现
 *
 * @author sports
 */
@Service
@RequiredArgsConstructor
public class SysUserServiceImpl extends ServiceImpl<SysUserMapper, SysUser> implements SysUserService {

    private static final String COLLEGE_RESPONSIBILITY = """
            SELECT 1 FROM college c
            WHERE c.id=sys_user.college_id AND c.responsible_teacher_id=sys_user.id
            """;

    private final PasswordEncoder passwordEncoder;
    private final CollegeDirectory colleges;
    private final JdbcTemplate jdbc;

    @Override
    public SysUser getByUsername(String username) {
        return baseMapper.selectByUsername(username);
    }

    @Override
    public IPage<UserVO> pageUsers(UserQueryDTO queryDTO) {
        Page<SysUser> page = new Page<>(queryDTO.getCurrent(), queryDTO.getSize());

        LambdaQueryWrapper<SysUser> wrapper = new LambdaQueryWrapper<>();
        wrapper.like(StringUtils.hasText(queryDTO.getUsername()), SysUser::getUsername, queryDTO.getUsername())
                .like(StringUtils.hasText(queryDTO.getRealName()), SysUser::getRealName, queryDTO.getRealName())
                .eq(StringUtils.hasText(queryDTO.getRole()), SysUser::getRole, queryDTO.getRole())
                .like(StringUtils.hasText(queryDTO.getStudentNo()), SysUser::getStudentNo, queryDTO.getStudentNo())
                .like(StringUtils.hasText(queryDTO.getCollege()), SysUser::getCollege, queryDTO.getCollege())
                .eq(queryDTO.getCollegeId() != null, SysUser::getCollegeId, queryDTO.getCollegeId())
                .eq(queryDTO.getStatus() != null, SysUser::getStatus, queryDTO.getStatus())
                .orderByDesc(SysUser::getCreateTime, SysUser::getId);
        Boolean collegeResponsible = queryDTO.getCollegeResponsible();
        if (collegeResponsible != null) {
            wrapper.eq(SysUser::getRole, "TEACHER")
                    .exists(collegeResponsible, COLLEGE_RESPONSIBILITY)
                    .notExists(!collegeResponsible, COLLEGE_RESPONSIBILITY);
        }

        IPage<SysUser> userPage = this.page(page, wrapper);

        IPage<UserVO> result = userPage.convert(this::convertToVO);
        loadResponsibilities(result.getRecords());
        return result;
    }

    private void loadResponsibilities(List<UserVO> users) {
        List<Long> collegeIds = users.stream().filter(user -> "TEACHER".equals(user.getRole()))
                .map(UserVO::getCollegeId).filter(Objects::nonNull).distinct().toList();
        if (collegeIds.isEmpty()) return;
        record ResponsibleTeacher(Long id, String name) {}
        String placeholders = String.join(",", Collections.nCopies(collegeIds.size(), "?"));
        Map<Long, ResponsibleTeacher> assignments = jdbc.query("""
                SELECT c.id, u.id AS teacher_id, u.real_name
                FROM college c JOIN sys_user u ON u.id=c.responsible_teacher_id AND u.college_id=c.id
                WHERE u.is_deleted=0 AND u.role='TEACHER' AND c.id IN (%s)
                """.formatted(placeholders), rows -> {
            Map<Long, ResponsibleTeacher> teachers = new HashMap<>();
            while (rows.next()) {
                teachers.put(rows.getLong("id"), new ResponsibleTeacher(rows.getLong("teacher_id"), rows.getString("real_name")));
            }
            return teachers;
        }, collegeIds.toArray());
        users.stream().filter(user -> "TEACHER".equals(user.getRole())).forEach(user -> {
            ResponsibleTeacher teacher = assignments.get(user.getCollegeId());
            if (teacher != null) {
                user.setCollegeResponsibleTeacherId(teacher.id());
                user.setCollegeResponsibleTeacherName(teacher.name());
            }
        });
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long createUser(UserDTO userDTO) {
        String username = userDTO.getUsername();
        if (!StringUtils.hasText(username) && "TEACHER".equals(userDTO.getRole())) {
            username = userDTO.getStudentNo();
            if (!StringUtils.hasText(username) || username.trim().length() < 4) {
                throw new BusinessException("请输入 4 至 20 位工号作为登录账号");
            }
            userDTO.setStudentNo(username.trim());
        }
        if (!StringUtils.hasText(username) || username.trim().length() < 4) {
            throw new BusinessException("请输入 4 至 20 位登录账号");
        }
        username = username.trim();
        if (getByUsername(username) != null) {
            throw new BusinessException(ResultCode.USER_ALREADY_EXISTS);
        }

        SysUser user = new SysUser();
        BeanUtils.copyProperties(userDTO, user, "gender", "college", "collegeId");
        user.setUsername(username);
        applyCollege(user, userDTO);
        applyGender(user, userDTO.getGender());

        if (!StringUtils.hasText(userDTO.getPassword())) {
            throw new BusinessException("创建用户时必须设置初始密码");
        }
        user.setPassword(passwordEncoder.encode(userDTO.getPassword()));

        // 设置默认状态
        if (user.getStatus() == null) {
            user.setStatus(1);
        }

        this.save(user);
        return user.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long createCollegeResponsibleTeacher(Long collegeId, UserDTO userDTO) {
        userDTO.setUsername(null);
        userDTO.setRole("TEACHER");
        userDTO.setCollegeId(collegeId);
        userDTO.setStatus(1);
        Long teacherId = createUser(userDTO);
        colleges.assignResponsibleTeacher(collegeId, teacherId);
        return teacherId;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateUser(Long id, UserDTO userDTO) {
        SysUser user = lockUser(id);
        Long previousCollege = user.getCollegeId();

        // 检查用户名是否被其他用户使用
        if (StringUtils.hasText(userDTO.getUsername()) && !userDTO.getUsername().equals(user.getUsername())) {
            SysUser existUser = getByUsername(userDTO.getUsername());
            if (existUser != null) {
                throw new BusinessException(ResultCode.USER_ALREADY_EXISTS);
            }
        }

        if (id.equals(SecurityUtils.getUserId())
                && (!"ADMIN".equals(userDTO.getRole()) || Integer.valueOf(0).equals(userDTO.getStatus()))) {
            throw new BusinessException("不能禁用当前账号或降低其管理权限");
        }
        if ("TEACHER".equals(user.getRole()) && Objects.equals(user.getStudentNo(), user.getUsername())
                && userDTO.getStudentNo() != null && !user.getStudentNo().equals(userDTO.getStudentNo())) {
            throw new BusinessException("该教练的工号用于登录，无法单独修改工号");
        }
        BeanUtils.copyProperties(userDTO, user, "password", "gender", "college", "collegeId", "username");
        if (StringUtils.hasText(userDTO.getUsername())) user.setUsername(userDTO.getUsername());
        applyCollege(user, userDTO);
        applyGender(user, userDTO.getGender());

        // 如果传了密码则更新密码
        if (StringUtils.hasText(userDTO.getPassword())) {
            user.setPassword(passwordEncoder.encode(userDTO.getPassword()));
        }

        this.updateById(user);
        if (previousCollege != null && (!Objects.equals(previousCollege, user.getCollegeId()) || !"TEACHER".equals(user.getRole()))) {
            colleges.clearResponsibleTeacher(previousCollege, id);
        }
        invalidateSessions(id);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteUser(Long id) {
        SysUser user = lockUser(id);
        if (id.equals(SecurityUtils.getUserId())) {
            throw new BusinessException("不能删除当前账号");
        }
        this.removeById(id);
        if (user.getCollegeId() != null) colleges.clearResponsibleTeacher(user.getCollegeId(), id);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void changePassword(Long userId, String oldPassword, String newPassword) {
        SysUser user = lockUser(userId);

        // 验证旧密码
        if (!passwordEncoder.matches(oldPassword, user.getPassword())) {
            throw new BusinessException(ResultCode.OLD_PASSWORD_ERROR);
        }

        // 更新密码
        updatePassword(userId, newPassword);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void resetPassword(Long userId, String password) {
        lockUser(userId);
        updatePassword(userId, password);
    }

    private SysUser lockUser(Long userId) {
        SysUser user = this.getOne(new LambdaQueryWrapper<SysUser>().eq(SysUser::getId, userId).last("FOR UPDATE"));
        if (user == null) {
            throw new BusinessException(ResultCode.USER_NOT_FOUND);
        }
        return user;
    }

    private void applyCollege(SysUser user, UserDTO input) {
        if (input.getCollegeId() != null || StringUtils.hasText(input.getCollege())) {
            CollegeDirectory.Entry college = colleges.require(input.getCollegeId(), input.getCollege());
            user.setCollegeId(college.id());
            user.setCollege(college.name());
        }
        if ("TEACHER".equals(user.getRole()) && user.getCollegeId() == null) {
            throw new BusinessException("创建或编辑教练账号时请选择所属学院");
        }
    }

    private void updatePassword(Long id, String password) {
        this.update(new LambdaUpdateWrapper<SysUser>().eq(SysUser::getId, id)
                .set(SysUser::getPassword, passwordEncoder.encode(password))
                .setSql("auth_version=auth_version+1"));
    }

    private void invalidateSessions(Long id) {
        this.update(new LambdaUpdateWrapper<SysUser>().eq(SysUser::getId, id).setSql("auth_version=auth_version+1"));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateStatus(Long userId, Integer status) {
        lockUser(userId);
        if (userId.equals(SecurityUtils.getUserId()) && Integer.valueOf(0).equals(status)) {
            throw new BusinessException("不能禁用当前账号");
        }
        this.update(new LambdaUpdateWrapper<SysUser>().eq(SysUser::getId, userId)
                .set(SysUser::getStatus, status).setSql("auth_version=auth_version+1"));
    }

    private void applyGender(SysUser user, String gender) {
        if (gender != null) {
            user.setGender("M".equals(gender) ? 1 : "F".equals(gender) ? 2 : 0);
        }
    }

    /**
     * 转换为 VO
     */
    private UserVO convertToVO(SysUser user) {
        UserVO vo = new UserVO();
        BeanUtils.copyProperties(user, vo);

        // 设置角色名称
        vo.setRoleName(getRoleName(user.getRole()));

        // 设置性别名称
        vo.setGenderName(getGenderName(user.getGender()));
        vo.setGender(Integer.valueOf(1).equals(user.getGender()) ? "M"
                : Integer.valueOf(2).equals(user.getGender()) ? "F" : null);

        // 设置状态名称
        vo.setStatusName(user.getStatus() == 1 ? "正常" : "禁用");

        return vo;
    }

    private String getRoleName(String role) {
        if (role == null) return "";
        return switch (role) {
            case "ADMIN" -> "系统管理员";
            case "EVENT_ADMIN" -> "赛事组织者";
            case "TEACHER" -> "教师";
            case "STUDENT" -> "学生";
            default -> role;
        };
    }

    private String getGenderName(Integer gender) {
        if (gender == null) return "";
        return switch (gender) {
            case 1 -> "男";
            case 2 -> "女";
            default -> "未知";
        };
    }

    @Override
    public UserVO getUserById(Long id) {
        SysUser user = this.getById(id);
        if (user == null) {
            throw new BusinessException(ResultCode.USER_NOT_FOUND);
        }
        UserVO result = convertToVO(user);
        loadResponsibilities(List.of(result));
        return result;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void toggleStatus(Long userId) {
        SysUser user = lockUser(userId);
        updateStatus(userId, user.getStatus() == 1 ? 0 : 1);
    }
}
