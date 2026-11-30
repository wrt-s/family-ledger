package com.family.ledger.app.transaction;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.family.ledger.api.transaction.TransactionCreateRequest;
import com.family.ledger.api.transaction.TransactionQuery;
import com.family.ledger.api.transaction.TransactionVO;
import com.family.ledger.app.transaction.TransactionService;
import com.family.ledger.common.Result;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/transactions")
@RequiredArgsConstructor
public class TransactionController {

    private final TransactionService transactionService;

    @PostMapping
    public Result<Long> create(@Valid @RequestBody TransactionCreateRequest req) {
        return Result.ok(transactionService.create(req));
    }

    @PutMapping("/{id}")
    public Result<Long> update(@PathVariable Long id, @Valid @RequestBody TransactionCreateRequest req) {
        return Result.ok(transactionService.update(id, req));
    }

    @GetMapping
    public Result<IPage<TransactionVO>> list(TransactionQuery q) {
        return Result.ok(transactionService.query(q));
    }

    @DeleteMapping("/{id}")
    public Result<Void> delete(@PathVariable Long id) {
        transactionService.delete(id);
        return Result.ok();
    }
}
