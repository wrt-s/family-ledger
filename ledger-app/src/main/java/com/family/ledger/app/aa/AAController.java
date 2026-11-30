package com.family.ledger.app.aa;

import com.family.ledger.api.aa.SettlementCreateRequest;
import com.family.ledger.api.aa.SettlementSummaryVO;
import com.family.ledger.app.aa.entity.Settlement;
import com.family.ledger.app.aa.entity.TxShare;
import com.family.ledger.common.Result;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/** AA 分摊与成员结算 */
@RestController
@RequestMapping("/api/aa")
@RequiredArgsConstructor
public class AAController {

    private final AAService aaService;

    /** 结算汇总：各成员净额 + 最少转账方案 */
    @GetMapping("/summary")
    public Result<SettlementSummaryVO> summary() {
        return Result.ok(aaService.summary());
    }

    /** 记录一笔还款 */
    @PostMapping("/settle")
    public Result<Long> settle(@Valid @RequestBody SettlementCreateRequest req) {
        return Result.ok(aaService.settle(req));
    }

    /** 结算历史 */
    @GetMapping("/settlements")
    public Result<List<Settlement>> history() {
        return Result.ok(aaService.history());
    }

    /** 某笔账单的分摊明细 */
    @GetMapping("/shares/{txId}")
    public Result<List<TxShare>> shares(@PathVariable Long txId) {
        return Result.ok(aaService.sharesOf(txId));
    }
}
