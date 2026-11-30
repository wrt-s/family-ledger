package com.family.ledger.app.backup;

import com.family.ledger.api.backup.BackupData;
import com.family.ledger.common.AccessGuard;
import com.family.ledger.common.Result;
import com.family.ledger.common.ResultCode;
import com.family.ledger.common.BizException;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.Map;

/** 数据备份与恢复。导出为 JSON 文件；导入为合并模式，不覆盖现有数据。 */
@RestController
@RequestMapping("/api/backup")
@RequiredArgsConstructor
public class BackupController {

    private final BackupService backupService;

    /** 导出当前家庭全部业务数据为 JSON 文件 */
    @GetMapping("/export")
    public void export(HttpServletResponse response) throws Exception {
        AccessGuard.requireFamily();
        BackupData data = backupService.exportData();
        String json = new com.fasterxml.jackson.databind.ObjectMapper()
                .writerWithDefaultPrettyPrinter().writeValueAsString(data);
        String filename = URLEncoder.encode("家庭账本备份-" + LocalDate.now() + ".json", StandardCharsets.UTF_8);
        response.setContentType("application/json;charset=UTF-8");
        response.setHeader("Content-Disposition", "attachment; filename=\"" + filename + "\"");
        response.getOutputStream().write(new byte[]{(byte) 0xEF, (byte) 0xBB, (byte) 0xBF});
        response.getOutputStream().write(json.getBytes(StandardCharsets.UTF_8));
        response.flushBuffer();
    }

    /** 合并导入。返回各类数据的新增数量 */
    @PostMapping("/import")
    public Result<Map<String, Integer>> importData(@RequestBody BackupData data) {
        try {
            return Result.ok(backupService.importData(data));
        } catch (BizException e) {
            throw e;
        } catch (Exception e) {
            throw new BizException(ResultCode.PARAM_ERROR.getCode(), "备份文件格式不正确");
        }
    }
}
