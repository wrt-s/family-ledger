package com.family.ledger.api.backup;

import lombok.Data;

import java.util.ArrayList;
import java.util.List;

/**
 * 家庭账本备份文件。仅包含当前家庭的业务数据，不含用户/密码。
 *
 * 导入策略：合并模式——按名称匹配复用账户/分类，账单按原 ID 去重，
 * 不会覆盖现有数据，可安全地在另一台设备或同一家庭重复导入。
 */
@Data
public class BackupData {
    /** 格式版本，便于后续兼容升级 */
    private String version = "1.0";
    /** 导出时间 */
    private String exportedAt;
    /** 家庭名称（仅用于展示，导入时不修改当前家庭） */
    private String familyName;
    private List<Account> accounts = new ArrayList<>();
    private List<Category> categories = new ArrayList<>();
    private List<Transaction> transactions = new ArrayList<>();
    private List<Budget> budgets = new ArrayList<>();
    private List<Share> shares = new ArrayList<>();
    private List<Settlement> settlements = new ArrayList<>();

    @Data
    public static class Account {
        private String name;
        private String type;
        private Long balanceCent;
        private String icon;
        private Integer sortOrder;
        private Boolean archived;
    }

    @Data
    public static class Category {
        private String name;
        private String type;
        private String icon;
        private Integer sortOrder;
        private Boolean builtIn;
        private Boolean archived;
    }

    @Data
    public static class Transaction {
        private Long originalId;
        private Long amountCent;
        private String type;
        private String accountName;
        private String toAccountName;
        private String categoryName;
        private String memberNickname;
        private String occurredDate;
        private String remark;
        private String source;
        private String currency;
        private Long originalAmountCent;
        private java.math.BigDecimal exchangeRate;
    }

    @Data
    public static class Budget {
        private String month;
        private String categoryName;
        private Long limitCent;
        private Integer alertPercent;
    }

    @Data
    public static class Share {
        private String memberNickname;
        private String txRemark;
        private String occurredDate;
        private Long shareCent;
        private Boolean settled;
    }

    @Data
    public static class Settlement {
        private String fromNickname;
        private String toNickname;
        private Long amountCent;
        private String remark;
        private String occurredDate;
    }
}
