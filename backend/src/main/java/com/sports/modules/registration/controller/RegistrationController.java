package com.sports.modules.registration.controller;

import com.sports.common.result.PageResult;
import com.sports.common.result.Result;
import com.sports.modules.registration.dto.RegistrationDTO;
import com.sports.modules.registration.service.RegistrationService;
import com.sports.modules.registration.vo.RegistrationVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.io.IOException;
import com.alibaba.excel.EasyExcel;
import jakarta.servlet.http.HttpServletResponse;
import java.nio.charset.StandardCharsets;
import java.net.URLEncoder;
import java.util.Objects;
import com.sports.modules.event.service.EventAccess;

/**
 * 报名 Controller
 *
 * @author sports
 */
@Tag(name = "报名管理", description = "报名的增删改查")
@RestController
@RequestMapping("/api/registrations")
@RequiredArgsConstructor
public class RegistrationController {

    private final RegistrationService registrationService;
    private final EventAccess eventAccess;

    @Operation(summary = "学生报名")
    @PostMapping
    @PreAuthorize("hasRole('STUDENT')")
    public Result<Long> register(@Valid @RequestBody RegistrationDTO dto) {
        Long id = registrationService.register(dto);
        return Result.success("报名成功", id);
    }

    @Operation(summary = "取消报名")
    @PostMapping("/{id}/cancel")
    @PreAuthorize("hasAnyRole('EVENT_ADMIN', 'STUDENT')")
    public Result<Void> cancelRegistration(@PathVariable Long id) {
        registrationService.cancelRegistration(id);
        return Result.success();
    }

    @Operation(summary = "审核报名")
    @PostMapping("/{id}/review")
    @PreAuthorize("hasAnyRole('EVENT_ADMIN', 'TEACHER')")
    public Result<Void> reviewRegistration(@PathVariable Long id,
                                           @RequestParam String status,
                                           @RequestParam(required = false) String remark) {
        registrationService.reviewRegistration(id, status, remark);
        return Result.success();
    }

    @Operation(summary = "审核通过")
    @PostMapping("/{id}/approve")
    @PreAuthorize("hasAnyRole('EVENT_ADMIN', 'TEACHER')")
    public Result<Void> approveRegistration(@PathVariable Long id) {
        registrationService.reviewRegistration(id, "APPROVED", null);
        return Result.success();
    }

    @Operation(summary = "审核拒绝")
    @PostMapping("/{id}/reject")
    @PreAuthorize("hasAnyRole('EVENT_ADMIN', 'TEACHER')")
    public Result<Void> rejectRegistration(@PathVariable Long id,
                                           @RequestParam(required = false) String reason) {
        registrationService.reviewRegistration(id, "REJECTED", reason);
        return Result.success();
    }

    @Operation(summary = "分页查询报名列表")
    @GetMapping
    @PreAuthorize("hasAnyRole('STUDENT', 'SUPER_ADMIN', 'EVENT_ADMIN', 'TEACHER')")
    public Result<PageResult<RegistrationVO>> pageRegistrations(
            @RequestParam(defaultValue = "1") Integer current,
            @RequestParam(defaultValue = "10") Integer size,
            @RequestParam(required = false) Long eventId,
            @RequestParam(required = false) Long sportItemId,
            @RequestParam(required = false) List<Long> sportItemIds,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String scope,
            @RequestParam(required = false) String keyword) {
        return Result.success(PageResult.of(registrationService.pageRegistrations(current, size, eventId, sportItemId, sportItemIds, status, scope, keyword)));
    }

    public record BatchReview(List<Long> ids, String status, String reason) {}

    @GetMapping("/project-summary")
    @PreAuthorize("hasAnyRole('STUDENT', 'SUPER_ADMIN', 'EVENT_ADMIN', 'TEACHER')")
    public Result<RegistrationVO.ProjectSummary> summarizeProject(@RequestParam Long eventId,
                                                                  @RequestParam Long sportItemId,
                                                                  @RequestParam(required = false) String scope) {
        return Result.success(registrationService.summarizeProject(eventId, sportItemId, scope));
    }

    @PostMapping("/batch-review")
    @PreAuthorize("hasAnyRole('EVENT_ADMIN', 'TEACHER')")
    public Result<Void> reviewBatch(@RequestBody BatchReview request) {
        registrationService.reviewBatch(request.ids(), request.status(), request.reason());
        return Result.success();
    }

    @GetMapping("/export")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'EVENT_ADMIN', 'TEACHER')")
    public void export(@RequestParam Long eventId, @RequestParam(required = false) Long sportItemId,
                       @RequestParam(required = false) String status,
                       @RequestParam(required = false) String scope,
                       HttpServletResponse response) throws IOException {
        eventAccess.requireVisible(eventId);
        List<RegistrationVO> records = registrationService.exportRegistrations(eventId, sportItemId, status, scope);
        List<List<String>> headings = List.of("赛事", "项目", "报名人", "学号", "院系", "状态", "审核意见", "队名", "队伍人数", "成员")
                .stream().map(List::of).toList();
        List<List<String>> rows = records.stream().map(row -> List.of(
                Objects.toString(row.getEventName(), ""), Objects.toString(row.getSportItemName(), ""),
                Objects.toString(row.getRealName(), ""), Objects.toString(row.getStudentNo(), ""),
                Objects.toString(row.getCollege(), ""), Objects.toString(row.getStatusName(), ""),
                Objects.toString(row.getAuditRemark(), ""), Objects.toString(row.getTeamName(), ""),
                Objects.toString(row.getTeamSize(), "1"), String.join("、", row.getMemberNames()))).toList();
        response.setContentType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
        response.setHeader("Content-Disposition", "attachment;filename*=utf-8''"
                + URLEncoder.encode("报名名单.xlsx", StandardCharsets.UTF_8));
        EasyExcel.write(response.getOutputStream()).head(headings).sheet("报名名单").doWrite(rows);
    }

    @Operation(summary = "获取我的报名列表")
    @GetMapping("/my")
    public Result<List<RegistrationVO>> getMyRegistrations() {
        return Result.success(registrationService.getMyRegistrations());
    }

    @Operation(summary = "检查是否已报名")
    @GetMapping("/check")
    public Result<Boolean> checkRegistration(@RequestParam Long eventId, @RequestParam Long sportItemId) {
        Long userId = com.sports.security.util.SecurityUtils.getUserId();
        return Result.success(registrationService.hasRegistered(eventId, sportItemId, userId));
    }
}
