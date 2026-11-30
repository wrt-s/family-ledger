package com.family.ledger.api.ai;

import lombok.Data;

import java.time.LocalDate;
import java.util.List;

/**
 * AI 解析出的账单草稿。注意：此类只用于前端展示与核对，
 * 用户确认后由前端把字段映射到 TransactionCreateRequest 走现有记账接口入库。
 */
@Data
public class ParseDraftVO {
    /** 金额，单位分 */
    private Long amountCent;
    /** EXPENSE / INCOME / TRANSFER */
    private String type;
    /** 匹配到的真实分类 ID，未匹配到为 null */
    private Long categoryId;
    private String categoryName;
    /** 匹配到的真实账户 ID，未匹配到为 null */
    private Long accountId;
    private String accountName;
    /** 转账目标账户 ID（type=TRANSFER 时） */
    private Long toAccountId;
    private String toAccountName;
    private LocalDate occurredDate;
    private String remark;
    /** 模型置信度 0-100，前端低分时高亮提示核对 */
    private Integer confidence;
    /** 原始输入，供用户核对 */
    private String rawText;
    /** 解析疑点提示，如"未识别到账户，请手动选择" */
    private List<String> warnings;
    /** 解析来源：AI=大模型（小布助手），LOCAL=本地规则降级 */
    private String source;
}
