package com.family.ledger.app.recurring;

import com.family.ledger.api.recurring.RecurringRuleRequest;
import com.family.ledger.api.recurring.RecurringRuleVO;
import com.family.ledger.common.Result;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/** 周期记账规则管理 */
@RestController
@RequestMapping("/api/recurring")
@RequiredArgsConstructor
public class RecurringController {

    private final RecurringService recurringService;

    @GetMapping
    public Result<List<RecurringRuleVO>> list() {
        return Result.ok(recurringService.list());
    }

    @PostMapping
    public Result<Void> create(@Valid @RequestBody RecurringRuleRequest req) {
        recurringService.create(req);
        return Result.ok();
    }

    @PutMapping("/{id}")
    public Result<Void> update(@PathVariable String id, @Valid @RequestBody RecurringRuleRequest req) {
        recurringService.update(id, req);
        return Result.ok();
    }

    @PostMapping("/{id}/toggle")
    public Result<Void> toggle(@PathVariable String id) {
        recurringService.toggle(id);
        return Result.ok();
    }

    @DeleteMapping("/{id}")
    public Result<Void> delete(@PathVariable String id) {
        recurringService.delete(id);
        return Result.ok();
    }

    /** 手动生成本月账单 */
    @PostMapping("/generate")
    public Result<Map<String, Integer>> generate(@RequestParam(required = false) String month) {
        String target = month == null || month.isBlank()
                ? java.time.YearMonth.now().toString() : month;
        return Result.ok(Map.of("generated", recurringService.generateForMonth(target)));
    }
}
