package com.family.ledger.app.ledger.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.family.ledger.app.ledger.entity.Account;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

@Mapper
public interface AccountMapper extends BaseMapper<Account> {

    /**
     * 原子增减余额。
     * allowNegative=0：非信用卡不允许结果为负（支出/转出）。
     * allowNegative=1：强制调整（删除回滚），优先保证账实一致。
     */
    @Update("UPDATE account SET balance_cent = balance_cent + #{delta}, updated_at = NOW() " +
            "WHERE id = #{id} AND deleted = 0 " +
            "AND (#{allowNegative} = 1 OR type = 'CREDIT' OR balance_cent + #{delta} >= 0)")
    int adjustBalance(@Param("id") Long id, @Param("delta") long delta, @Param("allowNegative") int allowNegative);

    /** 账户是否被账单引用（含作为转出/转入账户） */
    @Select("SELECT COUNT(1) FROM ledger_transaction WHERE (account_id = #{id} OR to_account_id = #{id}) AND deleted = 0")
    long countTransactions(@Param("id") Long id);
}
