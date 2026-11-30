package com.family.ledger.app.budget.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.family.ledger.app.budget.entity.Budget;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface BudgetMapper extends BaseMapper<Budget> {
}
