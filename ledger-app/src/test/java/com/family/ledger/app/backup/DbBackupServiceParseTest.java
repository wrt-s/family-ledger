package com.family.ledger.app.backup;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/** 不依赖本机 mysqldump，仅校验 JDBC URL 解析 */
class DbBackupServiceParseTest {

    @Test
    void parseStandardUrl() {
        var t = DbBackupService.parseJdbc(
                "jdbc:mysql://localhost:3306/family_ledger?useUnicode=true&characterEncoding=utf8");
        assertEquals("localhost", t.host());
        assertEquals(3306, t.port());
        assertEquals("family_ledger", t.database());
    }

    @Test
    void parseDefaultPort() {
        var t = DbBackupService.parseJdbc("jdbc:mysql://127.0.0.1/family_ledger");
        assertEquals("127.0.0.1", t.host());
        assertEquals(3306, t.port());
        assertEquals("family_ledger", t.database());
    }

    @Test
    void rejectNonMysql() {
        assertThrows(Exception.class, () ->
                DbBackupService.parseJdbc("jdbc:h2:mem:ledger_test"));
    }
}
