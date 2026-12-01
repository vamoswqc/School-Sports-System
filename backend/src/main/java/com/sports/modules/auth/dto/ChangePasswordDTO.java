package com.sports.modules.auth.dto;

import lombok.Data;

/**
 * 修改密码 DTO
 *
 * @author sports
 */
@Data
public class ChangePasswordDTO {

    @jakarta.validation.constraints.NotBlank(message = "请输入原密码")
    private String oldPassword;

    @jakarta.validation.constraints.NotBlank(message = "请输入新密码")
    @jakarta.validation.constraints.Size(min = 6, max = 20, message = "密码长度为6至20个字符")
    private String newPassword;

    @jakarta.validation.constraints.NotBlank(message = "请再次输入新密码")
    private String confirmPassword;
}
