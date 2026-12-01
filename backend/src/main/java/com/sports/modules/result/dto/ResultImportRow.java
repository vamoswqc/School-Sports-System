package com.sports.modules.result.dto;

import com.alibaba.excel.annotation.ExcelProperty;
import com.alibaba.excel.annotation.write.style.ColumnWidth;
import lombok.Data;

import java.math.BigDecimal;

/**
 * 成绩导入行（Excel 模板列）
 *
 * @author sports
 */
@Data
@ColumnWidth(18)
public class ResultImportRow {

    @ExcelProperty("学号")
    private String studentNo;

    @ExcelProperty("项目名称")
    private String sportItemName;

    @ExcelProperty("成绩")
    private BigDecimal score;

    @ExcelProperty("单位")
    private String unit;

    @ExcelProperty("名次")
    private Integer ranking;

    @ExcelProperty("积分")
    private Integer points;

    @ExcelProperty("备注")
    private String remark;

    @ExcelProperty("成绩状态")
    private String resultStatus;

    @ExcelProperty("胜负(1胜0负)")
    private Integer isWin;

    @ExcelProperty("比分或成绩说明")
    private String scoreText;
}
