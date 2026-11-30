package com.family.ledger.app.backup;

import com.family.ledger.api.backup.DbBackupFileVO;
import com.family.ledger.api.backup.DbBackupResultVO;
import com.family.ledger.app.config.RateLimitService;
import com.family.ledger.common.AccessGuard;
import com.family.ledger.common.Result;
import com.family.ledger.common.TenantContext;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * 整库备份运维接口。仅户主可触发/查看；不含文件下载，避免目录穿越。
 */
@RestController
@RequestMapping("/api/admin/db-backup")
@RequiredArgsConstructor
public class DbBackupAdminController {

    private final DbBackupService dbBackupService;
    private final RateLimitService rateLimitService;

    @PostMapping("/run")
    public Result<DbBackupResultVO> run() {
        AccessGuard.requireOwner();
        rateLimitService.check("db-backup:run:" + TenantContext.getUserId(), 3, 60_000);
        return Result.ok(dbBackupService.backupNow());
    }

    @GetMapping("/list")
    public Result<List<DbBackupFileVO>> list() {
        AccessGuard.requireOwner();
        return Result.ok(dbBackupService.listBackups());
    }
}
