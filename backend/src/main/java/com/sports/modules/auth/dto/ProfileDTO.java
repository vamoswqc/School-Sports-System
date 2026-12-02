package com.sports.modules.auth.dto;

import lombok.Data;

/**
 * 个人资料修改 DTO
 *
 * @author sports
 */
@Data
public class ProfileDTO {

    @jakarta.validation.constraints.Size(max = 50)
    private String realName;

    @jakarta.validation.constraints.Size(max = 20)
    private String studentNo;

    private String phone;

    @jakarta.validation.constraints.Email(message = "邮箱格式不正确")
    private String email;

    /**
     * 学院
     */
    @jakarta.validation.constraints.Size(max = 100)
    private String college;

    /**
     * 学院（前端旧字段别名）
     */
    @jakarta.validation.constraints.Size(max = 100)
    private String department;

    @jakarta.validation.constraints.Size(max = 50)
    private String className;

    /**
     * 性别：M-男 F-女
     */
    private String gender;
}
