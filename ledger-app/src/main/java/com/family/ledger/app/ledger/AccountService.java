package com.family.ledger.app.ledger;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.family.ledger.api.ledger.AccountCreateRequest;
import com.family.ledger.api.ledger.AccountUpdateRequest;
import com.family.ledger.api.ledger.AccountVO;
import com.family.ledger.app.ledger.entity.Account;
import com.family.ledger.app.ledger.mapper.AccountMapper;
import com.family.ledger.app.transaction.TransactionService;
import com.family.ledger.common.AccessGuard;
import com.family.ledger.common.BizException;
import com.family.ledger.common.ResultCode;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/** 家庭账户：列表与新建。余额变动由记账服务负责。 */
@Service
@RequiredArgsConstructor
public class AccountService {

    private final AccountMapper accountMapper;
    private final TransactionService transactionService;

    /** 兼容旧调用：默认不返回归档账户 */
    public List<AccountVO> listAccounts() {
        return listAccounts(false);
    }

    /** includeArchived=false 时只返回未归档账户，供新建账单下拉使用 */
    public List<AccountVO> listAccounts(boolean includeArchived) {
        AccessGuard.requireFamily();
        return accountMapper.selectList(new LambdaQueryWrapper<Account>()
                        .eq(!includeArchived, Account::getArchived, 0)
                        .orderByAsc(Account::getSortOrder))
                .stream()
                .map(a -> {
                    AccountVO vo = new AccountVO();
                    vo.setId(a.getId());
                    vo.setName(a.getName());
                    vo.setType(a.getType());
                    vo.setBalanceCent(a.getBalanceCent());
                    vo.setIcon(a.getIcon());
                    vo.setArchived(a.getArchived() != null && a.getArchived() == 1);
                    return vo;
                })
                .toList();
    }

    @Transactional(rollbackFor = Exception.class)
    public void updateAccount(Long id, AccountUpdateRequest req) {
        AccessGuard.requireManager();
        Account a = accountMapper.selectById(id);
        if (a == null) {
            throw new BizException(ResultCode.ACCOUNT_NOT_FOUND);
        }
        if (req.getName() != null && !req.getName().isBlank()) {
            a.setName(req.getName().trim());
        }
        if (req.getIcon() != null) {
            a.setIcon(req.getIcon());
        }
        if (req.getType() != null && !req.getType().isBlank()) {
            a.setType(req.getType().trim().toUpperCase());
        }
        if (req.getArchived() != null) {
            a.setArchived(req.getArchived() ? 1 : 0);
        }
        accountMapper.updateById(a);
    }

    /**
     * 删除账户：仅允许余额为 0 且无账单引用的账户，避免历史账实不符。
     * 有余额/有流水的账户请先归档。
     */
    @Transactional(rollbackFor = Exception.class)
    public void deleteAccount(Long id) {
        AccessGuard.requireManager();
        Account a = accountMapper.selectById(id);
        if (a == null) {
            throw new BizException(ResultCode.ACCOUNT_NOT_FOUND);
        }
        if (a.getBalanceCent() != null && a.getBalanceCent() != 0L) {
            throw new BizException(ResultCode.RESOURCE_IN_USE.getCode(), "账户余额不为 0，请先归档而非删除");
        }
        if (accountMapper.countTransactions(id) > 0) {
            throw new BizException(ResultCode.RESOURCE_IN_USE);
        }
        accountMapper.deleteById(id);
    }

    @Transactional(rollbackFor = Exception.class)
    public Long createAccount(AccountCreateRequest req) {
        Long familyId = AccessGuard.requireFamily();
        long initial = req.getInitialBalanceCent() == null ? 0L : req.getInitialBalanceCent();
        Account a = new Account();
        a.setFamilyId(familyId);
        a.setName(req.getName());
        a.setType(req.getType());
        // 先置 0，再通过 OPENING 流水入账，保证余额可由流水重放
        a.setBalanceCent(0L);
        a.setIcon(req.getIcon());
        a.setArchived(0);
        a.setSortOrder(0);
        a.setDeleted(0);
        accountMapper.insert(a);
        if (initial != 0) {
            transactionService.postOpening(a.getId(), initial, null);
        }
        return a.getId();
    }
}
