package com.family.ledger.api.backup;

import lombok.AllArgsConstructor;
import lombok.Data;

/** 整库备份文件列表项（仅元数据，不含内容） */
@Data
@AllArgsConstructor
public class DbBackupFileVO {
    private String fileName;
    private long sizeBytes;
    private long lastModifiedEpochMs;
}
