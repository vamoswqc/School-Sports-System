package com.sports.modules.result.controller;

import com.alibaba.excel.EasyExcel;
import com.alibaba.excel.ExcelWriter;
import com.alibaba.excel.write.metadata.WriteSheet;
import com.alibaba.excel.write.style.column.LongestMatchColumnWidthStyleStrategy;
import com.sports.common.result.PageResult;
import com.sports.common.result.Result;
import com.sports.modules.result.dto.ResultExportRow;
import com.sports.modules.result.dto.ResultImportRow;
import com.sports.modules.result.entity.CompetitionResult;
import com.sports.modules.result.service.CompetitionResultService;
import com.sports.modules.result.vo.CompetitionResultVO;
import com.sports.modules.result.vo.PublishedResultVO;
import com.sports.security.util.SecurityUtils;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * 比赛成绩 Controller
 *
 * @author sports
 */
@Tag(name = "成绩管理", description = "成绩的增删改查")
@RestController
@RequestMapping("/api/results")
@RequiredArgsConstructor
public class CompetitionResultController {

    private final CompetitionResultService competitionResultService;
    private final com.sports.modules.sportitem.service.ProjectCoachAccess projectCoaches;

    @GetMapping("/entry-projects")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'EVENT_ADMIN', 'TEACHER')")
    public Result<List<com.sports.modules.sportitem.service.ProjectCoachAccess.Project>> entryProjects() {
        return Result.success(projectCoaches.projects());
    }

    @GetMapping("/entry-participants")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'EVENT_ADMIN', 'TEACHER')")
    public Result<List<com.sports.modules.sportitem.service.ProjectCoachAccess.Participant>> entryParticipants(@RequestParam Long sportItemId) {
        return Result.success(projectCoaches.participants(sportItemId));
    }

    @Operation(summary = "分页查询成绩")
    @GetMapping
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'EVENT_ADMIN', 'TEACHER')")
    public Result<PageResult<CompetitionResultVO>> pageResults(
            @RequestParam(defaultValue = "1") Integer current,
            @RequestParam(defaultValue = "10") Integer size,
            @RequestParam(required = false) Long eventId,
            @RequestParam(required = false) Long sportItemId,
            @RequestParam(required = false) List<Long> sportItemIds,
            @RequestParam(required = false) Long userId,
            @RequestParam(required = false) Boolean published,
            @RequestParam(required = false) String keyword) {
        return Result.success(PageResult.of(competitionResultService.pageResultsVO(
                current, size, eventId, sportItemId, sportItemIds, userId, published, keyword)));
    }

    @Operation(summary = "获取成绩排名")
    @GetMapping("/ranking")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'EVENT_ADMIN', 'TEACHER')")
    public Result<List<CompetitionResult>> getRanking(@RequestParam Long eventId, @RequestParam Long sportItemId) {
        return Result.success(competitionResultService.getRankingByEventAndItem(eventId, sportItemId));
    }

    @Operation(summary = "获取可浏览的已发布赛事和项目")
    @GetMapping("/published/projects")
    @PreAuthorize("hasAnyRole('STUDENT', 'TEACHER', 'EVENT_ADMIN', 'SUPER_ADMIN')")
    public Result<List<PublishedResultVO.Project>> listPublishedProjects() {
        return Result.success(competitionResultService.listPublishedProjects());
    }

    @Operation(summary = "分页浏览已发布的项目成绩")
    @GetMapping("/published")
    @PreAuthorize("hasAnyRole('STUDENT', 'TEACHER', 'EVENT_ADMIN', 'SUPER_ADMIN')")
    public Result<PageResult<PublishedResultVO>> pagePublishedResults(@RequestParam Long eventId,
            @RequestParam Long sportItemId, @RequestParam(defaultValue = "1") Integer current,
            @RequestParam(defaultValue = "20") Integer size) {
        Long viewerId = SecurityUtils.isStudent() ? SecurityUtils.getUserId() : null;
        return Result.success(PageResult.of(competitionResultService.pagePublishedResults(
                current, size, eventId, sportItemId, viewerId)));
    }

    @Operation(summary = "获取我的成绩")
    @GetMapping("/my")
    public Result<List<CompetitionResultVO>> getMyResults() {
        Long userId = SecurityUtils.getUserId();
        return Result.success(competitionResultService.getMyResultsVO(userId));
    }

    @Operation(summary = "从对抗比分汇总项目成绩")
    @PostMapping("/sync-from-matches")
    @PreAuthorize("hasRole('TEACHER')")
    public Result<Integer> syncFromMatches(@RequestParam Long eventId, @RequestParam Long sportItemId) {
        return Result.success(competitionResultService.syncFromMatches(eventId, sportItemId));
    }

    @Operation(summary = "录入成绩")
    @PostMapping
    @PreAuthorize("hasRole('TEACHER')")
    public Result<Void> saveResult(@Valid @RequestBody CompetitionResult result) {
        competitionResultService.saveResult(result);
        return Result.success();
    }

    @Operation(summary = "批量录入成绩")
    @PostMapping("/batch")
    @PreAuthorize("hasRole('TEACHER')")
    public Result<Void> batchSaveResults(@RequestBody List<CompetitionResult> results) {
        competitionResultService.batchSaveResults(results);
        return Result.success();
    }

    @Operation(summary = "更新成绩")
    @PutMapping("/{id}")
    @PreAuthorize("hasRole('TEACHER')")
    public Result<Void> updateResult(@PathVariable Long id, @Valid @RequestBody CompetitionResult result) {
        result.setId(id);
        competitionResultService.updateResult(result);
        return Result.success();
    }

    @Operation(summary = "删除成绩")
    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('TEACHER')")
    public Result<Void> deleteResult(@PathVariable Long id) {
        competitionResultService.deleteResult(id);
        return Result.success();
    }

    @PutMapping("/{id}/publication")
    @PreAuthorize("hasAnyRole('EVENT_ADMIN', 'TEACHER')")
    public Result<Void> changePublication(@PathVariable Long id, @RequestParam boolean published) {
        competitionResultService.changePublication(id, published);
        return Result.success();
    }

    @GetMapping("/publication")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'EVENT_ADMIN', 'TEACHER')")
    public Result<PublishedResultVO.Preview> previewPublication(@RequestParam Long eventId,
            @RequestParam Long sportItemId, @RequestParam(defaultValue = "1") int current,
            @RequestParam(defaultValue = "20") int size) {
        return Result.success(competitionResultService.previewPublication(current, size, eventId, sportItemId));
    }

    @PutMapping("/publication")
    @PreAuthorize("hasAnyRole('EVENT_ADMIN', 'TEACHER')")
    public Result<Void> changeProjectPublication(@RequestParam Long eventId, @RequestParam Long sportItemId,
                                                   @RequestParam boolean published) {
        competitionResultService.changeProjectPublication(eventId, sportItemId, published);
        return Result.success();
    }

    @Operation(summary = "获取我的成绩统计")
    @GetMapping("/my/statistics")
    public Result<Map<String, Object>> getMyStatistics() {
        return Result.success(competitionResultService.getMyStatistics(SecurityUtils.getUserId()));
    }

    @Operation(summary = "导出成绩Excel")
    @GetMapping("/export")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'EVENT_ADMIN', 'TEACHER')")
    public void exportResults(@RequestParam(required = false) Long eventId,
                              @RequestParam(required = false) List<Long> sportItemIds,
                              HttpServletResponse response) throws IOException {
        List<ResultExportRow> rows = competitionResultService.listResultsVO(eventId).stream()
                .filter(vo -> sportItemIds == null || sportItemIds.isEmpty() || sportItemIds.contains(vo.getSportItemId()))
                .map(vo -> {
                    ResultExportRow row = new ResultExportRow();
                    row.setEventName(vo.getEventName());
                    row.setSportItemName(vo.getSportItemName());
                    row.setUserName(vo.getUserName());
                    row.setResultStatus(vo.getResultStatus());
                    row.setScoreText(vo.getScoreText());
                    row.setStudentNo(vo.getStudentNo());
                    row.setScore(vo.getScore());
                    row.setUnit(vo.getUnit());
                    row.setRanking(vo.getRanking());
                    row.setPoints(vo.getPoints());
                    row.setRemark(vo.getRemark());
                    return row;
                })
                .collect(Collectors.toList());

        String fileName = URLEncoder.encode("成绩导出.xlsx", StandardCharsets.UTF_8).replaceAll("\\+", "%20");
        response.setContentType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
        response.setCharacterEncoding("utf-8");
        response.setHeader("Content-Disposition", "attachment;filename*=utf-8''" + fileName);
        EasyExcel.write(response.getOutputStream(), ResultExportRow.class)
                .sheet("成绩")
                .doWrite(rows);
    }

    @Operation(summary = "下载成绩导入模板")
    @GetMapping("/template")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'EVENT_ADMIN', 'TEACHER')")
    public void downloadTemplate(@RequestParam(required = false) Long eventId,
                                 @RequestParam(required = false) Long sportItemId,
                                 @RequestParam(defaultValue = "false") boolean blank,
                                 HttpServletResponse response) throws IOException {
        response.setContentType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
        response.setCharacterEncoding("utf-8");
        if (sportItemId == null) {
            String fileName = URLEncoder.encode("成绩导入模板.xlsx", StandardCharsets.UTF_8).replaceAll("\\+", "%20");
            response.setHeader("Content-Disposition", "attachment;filename*=utf-8''" + fileName);
            EasyExcel.write(response.getOutputStream(), ResultImportRow.class)
                    .sheet("成绩导入")
                    .doWrite(List.of());
            return;
        }
        CompetitionResultService.ImportTemplate tpl = competitionResultService.buildImportTemplate(eventId, sportItemId, blank);
        String fileName = URLEncoder.encode(tpl.fileName(), StandardCharsets.UTF_8).replaceAll("\\+", "%20");
        response.setHeader("Content-Disposition", "attachment;filename*=utf-8''" + fileName);
        EasyExcel.write(response.getOutputStream())
                .head(tpl.head())
                .registerWriteHandler(new LongestMatchColumnWidthStyleStrategy())
                .sheet(tpl.sheetName())
                .doWrite(tpl.rows());
    }

    @Operation(summary = "批量下载成绩导入模板（每个项目一个 Sheet）")
    @GetMapping("/templates")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'EVENT_ADMIN', 'TEACHER')")
    public void downloadTemplates(@RequestParam Long eventId, @RequestParam List<Long> sportItemIds,
                                  @RequestParam(defaultValue = "false") boolean blank,
                                  HttpServletResponse response) throws IOException {
        List<CompetitionResultService.ImportTemplate> templates = new ArrayList<>();
        for (Long sportItemId : sportItemIds) {
            templates.add(competitionResultService.buildImportTemplate(eventId, sportItemId, blank));
        }
        if (templates.isEmpty()) {
            throw new IllegalArgumentException("请选择要导出成绩文件的项目");
        }
        response.setContentType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
        response.setCharacterEncoding("utf-8");
        String fileName = URLEncoder.encode("已选项目-成绩导入模板.xlsx", StandardCharsets.UTF_8).replaceAll("\\+", "%20");
        response.setHeader("Content-Disposition", "attachment;filename*=utf-8''" + fileName);
        ExcelWriter writer = EasyExcel.write(response.getOutputStream()).build();
        try {
            for (int i = 0; i < templates.size(); i++) {
                CompetitionResultService.ImportTemplate tpl = templates.get(i);
                String base = tpl.fileName().replace(".xlsx", "").replaceAll("[\\\\/:*?\\[\\]]", "_");
                String sheetName = (base.length() > 31 ? base.substring(0, 31) : base);
                WriteSheet sheet = EasyExcel.writerSheet(i, sheetName).head(tpl.head())
                        .registerWriteHandler(new LongestMatchColumnWidthStyleStrategy()).build();
                writer.write(tpl.rows(), sheet);
            }
        } finally {
            writer.finish();
        }
    }

    @Operation(summary = "导入成绩Excel")
    @PostMapping("/import")
    @PreAuthorize("hasRole('TEACHER')")
    public Result<Map<String, Object>> importResults(@RequestParam("file") MultipartFile file,
                                                     @RequestParam("eventId") Long eventId,
                                                     @RequestParam(value = "sportItemId", required = false) Long sportItemId) {
        return Result.success("导入完成", competitionResultService.importResults(eventId, sportItemId, file));
    }
}
