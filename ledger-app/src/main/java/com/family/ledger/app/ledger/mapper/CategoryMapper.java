package com.family.ledger.app.ledger.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.family.ledger.app.ledger.entity.Category;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface CategoryMapper extends BaseMapper<Category> {

    /** 分类是否被账单或预算引用 */
    @Select("SELECT COUNT(1) FROM ledger_transaction WHERE category_id = #{id} AND deleted = 0")
    long countTransactions(@Param("id") Long id);

    @Select("SELECT COUNT(1) FROM budget WHERE category_id = #{id} AND deleted = 0")
    long countBudgets(@Param("id") Long id);
}
