package com.family.ledger.app.report;

import com.family.ledger.api.report.AccountReconcileVO;
import com.family.ledger.api.report.ReportOverviewVO;
import com.family.ledger.api.report.TrendVO;
import com.family.ledger.app.report.ReportService;
import com.family.ledger.common.Result;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.List;

@RestController
@RequestMapping("/api/reports")
@RequiredArgsConstructor
public class ReportController {

    private final ReportService reportService;

    /** 月度总览：收支、分类占比、成员贡献 */
    @GetMapping("/overview")
    public Result<ReportOverviewVO> overview(@RequestParam String month) {
        return Result.ok(reportService.overview(month));
    }

    /** 近 N 月趋势 */
    @GetMapping("/trend")
    public Result<List<TrendVO>> trend(@RequestParam(defaultValue = "6") int months) {
        return Result.ok(reportService.trend(months));
    }

    /** 账户余额对账：账面 vs 流水重放 */
    @GetMapping("/reconcile")
    public Result<List<AccountReconcileVO>> reconcile() {
        return Result.ok(reportService.reconcile());
    }

    /** 导出指定月份流水 CSV（带 UTF-8 BOM，Excel 直接打开不乱码） */
    @GetMapping("/export")
    public void exportCsv(@RequestParam String month, HttpServletResponse response) throws IOException {
        String csv = reportService.exportCsv(month);
        String filename = URLEncoder.encode("家庭账单-" + month + ".csv", StandardCharsets.UTF_8);
        response.setContentType("text/csv;charset=UTF-8");
        response.setHeader("Content-Disposition", "attachment; filename=\"" + filename + "\"");
        response.getOutputStream().write(new byte[]{(byte) 0xEF, (byte) 0xBB, (byte) 0xBF});
        response.getOutputStream().write(csv.getBytes(StandardCharsets.UTF_8));
        response.flushBuffer();
    }
}
