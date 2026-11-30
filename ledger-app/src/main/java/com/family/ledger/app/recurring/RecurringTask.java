package com.family.ledger.app.recurring;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.YearMonth;

/** 每月 1 号凌晨 2 点自动生成上月周期账单（实际按规则指定日期入账） */
@Slf4j
@Component
@RequiredArgsConstructor
public class RecurringTask {

    private final RecurringService recurringService;

    @Scheduled(cron = "0 0 2 1 * ?")
    public void generateMonthly() {
        String month = YearMonth.now().toString();
        try {
            int n = recurringService.generateForMonth(month);
            log.info("周期记账定时任务完成 month={} generated={}", month, n);
        } catch (Exception e) {
            log.error("周期记账定时任务失败 month={}", month, e);
        }
    }
}
