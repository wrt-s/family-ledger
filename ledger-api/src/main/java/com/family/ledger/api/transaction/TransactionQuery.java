package com.family.ledger.api.transaction;

import lombok.Data;

import java.time.LocalDate;

/** 流水查询条件，月份必填以避免全表扫描。 */
@Data
public class TransactionQuery {
    private String month;
    private LocalDate from;
    private LocalDate to;
    private Long accountId;
    private Long categoryId;
    private Long memberId;
    private String type;
    /** 关键词：匹配备注或分类名（由 Service 转换） */
    private String keyword;
    private Integer page = 1;
    private Integer size = 20;
}
