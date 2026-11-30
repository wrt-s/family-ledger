package com.family.ledger.app.transaction.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.family.ledger.app.transaction.entity.TransactionRecord;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface TransactionMapper extends BaseMapper<TransactionRecord> {

    /** 删除前锁行，避免并发删除导致余额双次回滚 */
    @Select("SELECT * FROM ledger_transaction WHERE id = #{id} AND deleted = 0 FOR UPDATE")
    TransactionRecord lockById(@Param("id") Long id);
}
