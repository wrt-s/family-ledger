package com.family.ledger.app.ledger;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.family.ledger.app.ledger.entity.Account;
import com.family.ledger.app.ledger.entity.Category;
import com.family.ledger.app.ledger.mapper.AccountMapper;
import com.family.ledger.app.ledger.mapper.CategoryMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 新家庭默认数据初始化。
 * 家庭创建后若没有账户与分类，用户无法记第一笔账；这里一次性铺好常用账户与收支分类。
 * 幂等：已有任何账户则跳过，避免重复初始化。
 */
@Component
@RequiredArgsConstructor
public class DefaultDataInitializer {

    private final AccountMapper accountMapper;
    private final CategoryMapper categoryMapper;

    private record Acc(String name, String type, String icon, long balance) {}
    private record Cat(String name, String type, String icon, int sort) {}

    private static final List<Acc> DEFAULT_ACCOUNTS = List.of(
            new Acc("现金", "CASH", "💵", 0),
            new Acc("微信钱包", "WECHAT", "💬", 0),
            new Acc("支付宝", "ALIPAY", "🔵", 0),
            new Acc("银行卡", "DEBIT", "💳", 0),
            new Acc("信用卡", "CREDIT", "🏦", 0)
    );

    private static final List<Cat> DEFAULT_CATEGORIES = List.of(
            new Cat("餐饮", "EXPENSE", "🍚", 1),
            new Cat("交通", "EXPENSE", "🚕", 2),
            new Cat("购物", "EXPENSE", "🛍️", 3),
            new Cat("居住", "EXPENSE", "🏠", 4),
            new Cat("娱乐", "EXPENSE", "🎮", 5),
            new Cat("医疗", "EXPENSE", "💊", 6),
            new Cat("教育", "EXPENSE", "📚", 7),
            new Cat("通讯", "EXPENSE", "📱", 8),
            new Cat("人情", "EXPENSE", "🎁", 9),
            new Cat("其他支出", "EXPENSE", "📦", 10),
            new Cat("工资", "INCOME", "💰", 11),
            new Cat("奖金", "INCOME", "🏆", 12),
            new Cat("理财", "INCOME", "📈", 13),
            new Cat("其他收入", "INCOME", "🧧", 14)
    );

    public void init(Long familyId) {
        Long accCount = accountMapper.selectCount(new LambdaQueryWrapper<Account>()
                .eq(Account::getFamilyId, familyId));
        if (accCount != null && accCount > 0) {
            return;
        }
        LocalDateTime now = LocalDateTime.now();
        for (Acc a : DEFAULT_ACCOUNTS) {
            Account account = new Account();
            account.setFamilyId(familyId);
            account.setName(a.name());
            account.setType(a.type());
            account.setIcon(a.icon());
            account.setBalanceCent(a.balance());
            account.setSortOrder(0);
            account.setArchived(0);
            account.setDeleted(0);
            account.setCreatedAt(now);
            account.setUpdatedAt(now);
            accountMapper.insert(account);
        }
        for (Cat c : DEFAULT_CATEGORIES) {
            Category category = new Category();
            category.setFamilyId(familyId);
            category.setName(c.name());
            category.setType(c.type());
            category.setIcon(c.icon());
            category.setSortOrder(c.sort());
            category.setBuiltIn(1);
            category.setArchived(0);
            category.setDeleted(0);
            category.setCreatedAt(now);
            category.setUpdatedAt(now);
            categoryMapper.insert(category);
        }
    }
}
