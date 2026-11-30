package com.family.ledger.app.backup;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** 整库定时备份。默认每天 03:00，避开周期账单每月 1 号 02:00。 */
@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "app.db-backup.enabled", havingValue = "true")
public class DbBackupTask {

    private final DbBackupService dbBackupService;

    @Scheduled(cron = "${app.db-backup.cron:0 0 3 * * ?}")
    public void runScheduledBackup() {
        try {
            var result = dbBackupService.backupNow();
            log.info("定时整库备份成功 file={} size={}B pruned={}",
                    result.getFileName(), result.getSizeBytes(), result.getPrunedCount());
        } catch (Exception e) {
            log.error("定时整库备份失败", e);
        }
    }
}
