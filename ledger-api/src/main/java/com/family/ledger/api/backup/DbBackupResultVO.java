package com.family.ledger.api.backup;

import lombok.AllArgsConstructor;
import lombok.Data;

/** 一次整库备份执行结果 */
@Data
@AllArgsConstructor
public class DbBackupResultVO {
    private String fileName;
    private long sizeBytes;
    private long durationMs;
    private int prunedCount;
}
