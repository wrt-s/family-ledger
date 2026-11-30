package com.family.ledger.app.budget;

import com.family.ledger.api.ledger.BudgetSetRequest;
import com.family.ledger.api.ledger.BudgetVO;
import com.family.ledger.app.budget.BudgetService;
import com.family.ledger.common.Result;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/budgets")
@RequiredArgsConstructor
public class BudgetController {

    private final BudgetService budgetService;

    @PostMapping
    public Result<Void> set(@Valid @RequestBody BudgetSetRequest req) {
        budgetService.set(req);
        return Result.ok();
    }

    @GetMapping
    public Result<List<BudgetVO>> list(@RequestParam String month) {
        return Result.ok(budgetService.list(month));
    }
}
