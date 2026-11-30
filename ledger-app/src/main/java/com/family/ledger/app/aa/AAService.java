package com.family.ledger.app.aa;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.family.ledger.api.aa.BalanceVO;
import com.family.ledger.api.aa.SettlementCreateRequest;
import com.family.ledger.api.aa.SettlementSummaryVO;
import com.family.ledger.api.aa.TransferPlanVO;
import com.family.ledger.app.aa.entity.Settlement;
import com.family.ledger.app.aa.entity.TxShare;
import com.family.ledger.app.aa.mapper.SettlementMapper;
import com.family.ledger.app.aa.mapper.TxShareMapper;
import com.family.ledger.app.family.entity.FamilyMember;
import com.family.ledger.app.family.mapper.FamilyMemberMapper;
import com.family.ledger.app.transaction.entity.TransactionRecord;
import com.family.ledger.app.transaction.mapper.TransactionMapper;
import com.family.ledger.common.AccessGuard;
import com.family.ledger.common.BizException;
import com.family.ledger.common.ResultCode;
import com.family.ledger.common.TenantContext;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.*;
import java.util.stream.Collectors;

/**
 * AA 分摊与结算。
 *
 * 净额口径：net[x] = 别人欠 x 的金额（正=应收，负=应付）。
 * - 每笔 AA 支出：付款人 net += (总额 - 自己份额)，其余参与者 net -= 自己份额
 * - 每笔还款(from→to amt)：net[from] += amt，net[to] -= amt（债务清偿）
 * 最后用贪心配对生成最少笔数转账方案。
 */
@Service
@RequiredArgsConstructor
public class AAService {

    private final TxShareMapper shareMapper;
    private final SettlementMapper settlementMapper;
    private final TransactionMapper transactionMapper;
    private final FamilyMemberMapper memberMapper;
    private final com.family.ledger.app.notification.NotificationService notificationService;

    /**
     * 为一条支出账单写入 AA 分摊明细。
     * @param txId      账单 ID
     * @param amount    总额（分）
     * @param payerId   垫付人 userId
     * @param userIds   参与分摊的 userId（含或不含垫付人均可）
     */
    @Transactional(rollbackFor = Exception.class)
    public void createShares(Long txId, long amount, Long payerId, List<Long> userIds) {
        if (userIds == null || userIds.isEmpty()) {
            return;
        }
        Long familyId = AccessGuard.requireFamily();
        // 去重保序
        LinkedHashSet<Long> set = new LinkedHashSet<>(userIds);
        if (!set.contains(payerId)) {
            set.add(payerId);
        }
        // 校验都是本家庭成员
        for (Long uid : set) {
            if (memberMapper.findRole(uid, familyId) == null) {
                throw new BizException(ResultCode.MEMBER_NOT_FOUND.getCode(), "分摊成员不是本家庭成员: " + uid);
            }
        }
        int n = set.size();
        long base = amount / n;
        long remainder = amount % n;
        // 余数给垫付人，避免总额对不上
        for (Long uid : set) {
            long share = base + (uid.equals(payerId) ? remainder : 0L);
            TxShare s = new TxShare();
            s.setFamilyId(familyId);
            s.setTxId(txId);
            s.setUserId(uid);
            s.setShareCent(share);
            // 垫付人自己的份额无需偿还，直接标记已结
            s.setSettled(uid.equals(payerId) ? 1 : 0);
            shareMapper.insert(s);
        }
    }

    /** 编辑账单时重建分摊：先删旧分摊再写新的 */
    @Transactional(rollbackFor = Exception.class)
    public void replaceShares(Long txId, long amount, Long payerId, List<Long> userIds) {
        shareMapper.delete(new LambdaQueryWrapper<TxShare>().eq(TxShare::getTxId, txId));
        createShares(txId, amount, payerId, userIds);
    }

    /** 结算汇总：各成员净额 + 最少转账方案 */
    public SettlementSummaryVO summary() {
        Long familyId = AccessGuard.requireFamily();

        List<TxShare> shares = shareMapper.selectList(new LambdaQueryWrapper<TxShare>()
                .eq(TxShare::getSettled, 0));
        Map<Long, Long> net = new HashMap<>();
        Map<Long, String> names = memberNames(familyId);

        for (TxShare s : shares) {
            TransactionRecord tx = transactionMapper.selectById(s.getTxId());
            if (tx == null || !"EXPENSE".equals(tx.getType())) {
                continue;
            }
            Long payer = tx.getMemberId();
            if (payer == null || payer.equals(s.getUserId())) {
                continue;
            }
            net.merge(payer, s.getShareCent(), Long::sum);
            net.merge(s.getUserId(), -s.getShareCent(), Long::sum);
        }

        // 已记录的还款纳入净额
        List<Settlement> settlements = settlementMapper.selectList(null);
        for (Settlement st : settlements) {
            net.merge(st.getFromUserId(), st.getAmountCent(), Long::sum);
            net.merge(st.getToUserId(), -st.getAmountCent(), Long::sum);
        }

        // 移除净额为 0 的
        net.entrySet().removeIf(e -> e.getValue() == 0);

        List<BalanceVO> balances = net.entrySet().stream()
                .map(e -> new BalanceVO(e.getKey(), names.getOrDefault(e.getKey(), "unknown"),
                        Math.max(e.getValue(), 0), Math.max(-e.getValue(), 0), e.getValue()))
                .sorted(Comparator.comparing(BalanceVO::getNetCent).reversed())
                .toList();

        return new SettlementSummaryVO(balances, buildPlans(net, names));
    }

    /** 贪心最小转账：债权人（net>0）与债务人（net<0）双指针配对 */
    private List<TransferPlanVO> buildPlans(Map<Long, Long> net, Map<Long, String> names) {
        PriorityQueue<Map.Entry<Long, Long>> creditors = new PriorityQueue<>(
                Comparator.<Map.Entry<Long, Long>>comparingLong(Map.Entry::getValue).reversed());
        PriorityQueue<Map.Entry<Long, Long>> debtors = new PriorityQueue<>(
                Comparator.comparingLong(Map.Entry::getValue));
        net.forEach((uid, v) -> {
            if (v > 0) creditors.add(Map.entry(uid, v));
            else if (v < 0) debtors.add(Map.entry(uid, v));
        });

        List<TransferPlanVO> plans = new ArrayList<>();
        while (!creditors.isEmpty() && !debtors.isEmpty()) {
            var c = creditors.poll();
            var d = debtors.poll();
            long amount = Math.min(c.getValue(), -d.getValue());
            plans.add(new TransferPlanVO(d.getKey(), names.getOrDefault(d.getKey(), "unknown"),
                    c.getKey(), names.getOrDefault(c.getKey(), "unknown"), amount));
            long cLeft = c.getValue() - amount;
            long dLeft = d.getValue() + amount;
            if (cLeft > 0) creditors.add(Map.entry(c.getKey(), cLeft));
            if (dLeft < 0) debtors.add(Map.entry(d.getKey(), dLeft));
        }
        return plans;
    }

    /** 记录一笔还款 */
    @Transactional(rollbackFor = Exception.class)
    public Long settle(SettlementCreateRequest req) {
        Long familyId = AccessGuard.requireFamily();
        if (req.getFromUserId().equals(req.getToUserId())) {
            throw new BizException(ResultCode.PARAM_ERROR.getCode(), "付款人与收款人不能相同");
        }
        if (req.getAmountCent() == null || req.getAmountCent() <= 0) {
            throw new BizException(ResultCode.PARAM_ERROR.getCode(), "结算金额必须大于 0");
        }
        Settlement s = new Settlement();
        s.setFamilyId(familyId);
        s.setFromUserId(req.getFromUserId());
        s.setToUserId(req.getToUserId());
        s.setAmountCent(req.getAmountCent());
        s.setRemark(req.getRemark());
        s.setOccurredDate(req.getOccurredDate() == null ? LocalDate.now() : req.getOccurredDate());
        settlementMapper.insert(s);
        // 通知收款方
        FamilyMember payer = memberMapper.findRole(req.getFromUserId(), familyId);
        FamilyMember payee = memberMapper.findRole(req.getToUserId(), familyId);
        String payerName = payer == null ? "成员" : (payer.getNickname() == null ? "成员" : payer.getNickname());
        notificationService.notify(familyId, req.getToUserId(), "AA",
                "收到 AA 还款",
                payerName + " 向你还款 ¥" + String.format("%.2f", req.getAmountCent() / 100.0)
                        + (req.getRemark() == null ? "" : "（" + req.getRemark() + "）"),
                "aa");
        return s.getId();
    }

    /** 结算历史 */
    public List<Settlement> history() {
        AccessGuard.requireFamily();
        return settlementMapper.selectList(new LambdaQueryWrapper<Settlement>()
                .orderByDesc(Settlement::getOccurredDate));
    }

    /** 指定账单的分摊明细 */
    public List<TxShare> sharesOf(Long txId) {
        AccessGuard.requireFamily();
        return shareMapper.selectList(new LambdaQueryWrapper<TxShare>().eq(TxShare::getTxId, txId));
    }

    private Map<Long, String> memberNames(Long familyId) {
        // 走租户插件自动限定当前家庭
        return memberMapper.selectList(null).stream()
                .collect(Collectors.toMap(FamilyMember::getUserId, FamilyMember::getNickname, (a, b) -> a));
    }
}
