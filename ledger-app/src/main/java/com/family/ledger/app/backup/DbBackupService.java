package com.family.ledger.app.backup;

import com.family.ledger.api.backup.DbBackupFileVO;
import com.family.ledger.api.backup.DbBackupResultVO;
import com.family.ledger.common.BizException;
import com.family.ledger.common.ResultCode;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import java.util.zip.GZIPOutputStream;

/**
 * 整库逻辑备份：调用本机 mysqldump，gzip 落盘并按保留天数清理。
 * 与家庭 JSON 导出（BackupService）互补，用于灾难恢复。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class DbBackupService {

    private static final Pattern JDBC_MYSQL = Pattern.compile(
            "^jdbc:mysql://([^:/?]+)(?::(\\d+))?/([^?]+)");
    private static final DateTimeFormatter FILE_TS =
            DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss");
    private static final long DUMP_TIMEOUT_MINUTES = 30;

    private final DbBackupProperties props;

    @Value("${spring.datasource.url}")
    private String jdbcUrl;

    @Value("${spring.datasource.username}")
    private String dbUser;

    @Value("${spring.datasource.password:}")
    private String dbPassword;

    public DbBackupResultVO backupNow() {
        long start = System.currentTimeMillis();
        DbTarget target = parseJdbc(jdbcUrl);
        Path dir = Paths.get(props.getDir()).toAbsolutePath().normalize();
        try {
            Files.createDirectories(dir);
        } catch (IOException e) {
            throw new BizException(ResultCode.SERVER_ERROR.getCode(), "无法创建备份目录: " + dir);
        }

        String stamp = LocalDateTime.now().format(FILE_TS);
        String baseName = target.database() + "_" + stamp;
        Path sqlPath = dir.resolve(baseName + ".sql");
        Path gzPath = dir.resolve(baseName + ".sql.gz");

        try {
            runMysqldump(target, sqlPath);
            gzipFile(sqlPath, gzPath);
            Files.deleteIfExists(sqlPath);
        } catch (BizException e) {
            cleanupQuietly(sqlPath, gzPath);
            throw e;
        } catch (Exception e) {
            cleanupQuietly(sqlPath, gzPath);
            log.error("整库备份失败", e);
            throw new BizException(ResultCode.SERVER_ERROR.getCode(),
                    "整库备份失败: " + e.getMessage());
        }

        long size;
        try {
            size = Files.size(gzPath);
        } catch (IOException e) {
            throw new BizException(ResultCode.SERVER_ERROR.getCode(), "无法读取备份文件大小");
        }
        int pruned = prune();
        long duration = System.currentTimeMillis() - start;
        log.info("整库备份完成 file={} size={}B durationMs={} pruned={}",
                gzPath.getFileName(), size, duration, pruned);
        return new DbBackupResultVO(gzPath.getFileName().toString(), size, duration, pruned);
    }

    /** 列出备份目录下的 .sql.gz（按修改时间倒序） */
    public List<DbBackupFileVO> listBackups() {
        Path dir = Paths.get(props.getDir()).toAbsolutePath().normalize();
        if (!Files.isDirectory(dir)) {
            return List.of();
        }
        List<DbBackupFileVO> list = new ArrayList<>();
        try (Stream<Path> stream = Files.list(dir)) {
            stream.filter(p -> {
                        String n = p.getFileName().toString();
                        return n.endsWith(".sql.gz") && !n.contains("..") && !n.contains("/") && !n.contains("\\");
                    })
                    .sorted(Comparator.comparingLong((Path p) -> p.toFile().lastModified()).reversed())
                    .forEach(p -> {
                        try {
                            list.add(new DbBackupFileVO(
                                    p.getFileName().toString(),
                                    Files.size(p),
                                    Files.getLastModifiedTime(p).toMillis()));
                        } catch (IOException ignored) {
                            // skip unreadable
                        }
                    });
        } catch (IOException e) {
            throw new BizException(ResultCode.SERVER_ERROR.getCode(), "无法列出备份目录");
        }
        return list;
    }

    /** 删除超过保留天数的 .sql.gz */
    public int prune() {
        Path dir = Paths.get(props.getDir()).toAbsolutePath().normalize();
        if (!Files.isDirectory(dir) || props.getRetentionDays() <= 0) {
            return 0;
        }
        long cutoff = Instant.now().toEpochMilli()
                - TimeUnit.DAYS.toMillis(props.getRetentionDays());
        int deleted = 0;
        try (Stream<Path> stream = Files.list(dir)) {
            for (Path p : stream.filter(x -> x.getFileName().toString().endsWith(".sql.gz")).toList()) {
                try {
                    if (Files.getLastModifiedTime(p).toMillis() < cutoff) {
                        Files.deleteIfExists(p);
                        deleted++;
                        log.info("清理过期备份 file={}", p.getFileName());
                    }
                } catch (IOException e) {
                    log.warn("删除过期备份失败 file={}", p.getFileName(), e);
                }
            }
        } catch (IOException e) {
            log.warn("扫描备份目录失败 dir={}", dir, e);
        }
        return deleted;
    }

    private void runMysqldump(DbTarget target, Path sqlPath) throws IOException, InterruptedException {
        List<String> cmd = new ArrayList<>();
        cmd.add(props.getMysqldumpPath());
        cmd.add("-h");
        cmd.add(target.host());
        cmd.add("-P");
        cmd.add(String.valueOf(target.port()));
        cmd.add("-u");
        cmd.add(dbUser);
        cmd.add("--single-transaction");
        cmd.add("--routines");
        cmd.add("--triggers");
        cmd.add("--default-character-set=utf8mb4");
        cmd.add("--result-file=" + sqlPath.toAbsolutePath());
        cmd.add(target.database());

        ProcessBuilder pb = new ProcessBuilder(cmd);
        pb.redirectErrorStream(true);
        if (dbPassword != null && !dbPassword.isEmpty()) {
            pb.environment().put("MYSQL_PWD", dbPassword);
        }

        Process process = pb.start();
        String output;
        try (InputStream in = process.getInputStream()) {
            output = new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
        boolean finished = process.waitFor(DUMP_TIMEOUT_MINUTES, TimeUnit.MINUTES);
        if (!finished) {
            process.destroyForcibly();
            throw new BizException(ResultCode.SERVER_ERROR.getCode(), "mysqldump 超时");
        }
        int code = process.exitValue();
        if (code != 0) {
            String hint = output == null || output.isBlank() ? ("exit=" + code) : output.trim();
            if (hint.length() > 500) {
                hint = hint.substring(0, 500) + "...";
            }
            log.error("mysqldump 失败: {}", hint);
            throw new BizException(ResultCode.SERVER_ERROR.getCode(),
                    "mysqldump 失败，请检查 MYSQLDUMP_PATH 与数据库连通性: " + hint);
        }
        if (!Files.isRegularFile(sqlPath) || Files.size(sqlPath) == 0) {
            throw new BizException(ResultCode.SERVER_ERROR.getCode(), "mysqldump 未生成有效 SQL 文件");
        }
    }

    private static void gzipFile(Path src, Path dest) throws IOException {
        try (InputStream in = Files.newInputStream(src);
             OutputStream out = new GZIPOutputStream(Files.newOutputStream(dest))) {
            in.transferTo(out);
        }
    }

    private static void cleanupQuietly(Path... paths) {
        for (Path p : paths) {
            try {
                Files.deleteIfExists(p);
            } catch (IOException ignored) {
                // best effort
            }
        }
    }

    static DbTarget parseJdbc(String url) {
        if (url == null || url.isBlank()) {
            throw new BizException(ResultCode.SERVER_ERROR.getCode(), "数据源 URL 未配置");
        }
        Matcher m = JDBC_MYSQL.matcher(url.trim());
        if (!m.find()) {
            throw new BizException(ResultCode.SERVER_ERROR.getCode(),
                    "仅支持 jdbc:mysql:// 数据源做整库备份");
        }
        String host = m.group(1);
        int port = m.group(2) == null ? 3306 : Integer.parseInt(m.group(2));
        String database = m.group(3);
        if (database.endsWith("/")) {
            database = database.substring(0, database.length() - 1);
        }
        return new DbTarget(host, port, database);
    }

    record DbTarget(String host, int port, String database) {}
}
