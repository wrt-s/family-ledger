package com.family.ledger.app.recurring.mapper;

import com.baomidou.mybatisplus.annotation.InterceptorIgnore;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.family.ledger.app.recurring.entity.RecurringRule;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;

import java.util.List;

@Mapper
public interface RecurringRuleMapper extends BaseMapper<RecurringRule> {

    /** 定时任务跨家庭扫描：绕过租户插件 */
    @InterceptorIgnore(tenantLine = "true")
    @Select("SELECT * FROM recurring_rule WHERE deleted = 0 AND enabled = 1 " +
            "AND (last_run_month IS NULL OR last_run_month <> #{month})")
    List<RecurringRule> findPending(String month);
}
