package com.family.ledger.app.backup;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Data
@Component
@ConfigurationProperties(prefix = "app.db-backup")
public class DbBackupProperties {

    private boolean enabled = false;
    private String cron = "0 0 3 * * ?";
    private String dir = "./data/db-backup";
    private int retentionDays = 7;
    private String mysqldumpPath = "mysqldump";
}
