package com.sports.modules.registration.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

/**
 * 报名 DTO
 *
 * @author sports
 */
@Data
public class RegistrationDTO {

    /**
     * 赛事ID
     */
    @NotNull(message = "赛事ID不能为空")
    private Long eventId;

    /**
     * 运动项目ID
     */
    @NotNull(message = "运动项目ID不能为空")
    private Long sportItemId;

    /**
     * 报名备注
     */
    @jakarta.validation.constraints.Size(max = 255, message = "备注最多255个字符")
    private String remark;

    @jakarta.validation.constraints.Size(max = 60, message = "队名最多60个字符")
    private String teamName;

    @jakarta.validation.constraints.Size(max = 49, message = "每队最多50人")
    private java.util.List<String> memberStudentNos;
}