package com.family.ledger.app.config;

import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import com.baomidou.mybatisplus.extension.plugins.handler.TenantLineHandler;
import com.baomidou.mybatisplus.extension.plugins.inner.PaginationInnerInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.TenantLineInnerInterceptor;
import com.family.ledger.common.TenantContext;
import net.sf.jsqlparser.expression.Expression;
import net.sf.jsqlparser.expression.LongValue;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.Set;

/**
 * MyBatis-Plus 插件配置 —— 全系统数据隔离的核心。
 * 租户插件自动为所有含 family_id 的表追加 WHERE family_id = 当前用户的家庭，
 * 业务 SQL 无需也不应手写该条件。
 */
@Configuration
public class MybatisPlusConfig {

    /** 全局表：不带 family_id，租户插件必须放行，否则登录时查 sys_user 会报错 */
    private static final Set<String> IGNORE_TABLES = Set.of("sys_user");

    @Bean
    public MybatisPlusInterceptor mybatisPlusInterceptor() {
        MybatisPlusInterceptor interceptor = new MybatisPlusInterceptor();

        TenantLineInnerInterceptor tenant = new TenantLineInnerInterceptor(new TenantLineHandler() {
            @Override
            public Expression getTenantId() {
                Long familyId = TenantContext.getFamilyId();
                // 未登录场景下给一个不可能命中的值，防止查出任何数据
                return new LongValue(familyId == null ? -1L : familyId);
            }

            @Override
            public String getTenantIdColumn() {
                return "family_id";
            }

            @Override
            public boolean ignoreTable(String tableName) {
                return IGNORE_TABLES.contains(tableName);
            }
        });
        interceptor.addInnerInterceptor(tenant);

        // 分页插件，必须放在租户插件之后
        interceptor.addInnerInterceptor(new PaginationInnerInterceptor());
        return interceptor;
    }
}
