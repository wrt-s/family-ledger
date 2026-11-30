package com.family.ledger.app.ledger;

import com.family.ledger.api.ledger.AccountCreateRequest;
import com.family.ledger.api.ledger.AccountUpdateRequest;
import com.family.ledger.api.ledger.AccountVO;
import com.family.ledger.api.ledger.CategoryCreateRequest;
import com.family.ledger.api.ledger.CategoryUpdateRequest;
import com.family.ledger.app.ledger.entity.Category;
import com.family.ledger.common.Result;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/ledger")
@RequiredArgsConstructor
public class LedgerConfigController {

    private final AccountService accountService;
    private final CategoryService categoryService;

    @GetMapping("/accounts")
    public Result<List<AccountVO>> accounts(@RequestParam(defaultValue = "false") boolean includeArchived) {
        return Result.ok(accountService.listAccounts(includeArchived));
    }

    @PostMapping("/accounts")
    public Result<Long> createAccount(@Valid @RequestBody AccountCreateRequest req) {
        return Result.ok(accountService.createAccount(req));
    }

    @PutMapping("/accounts/{id}")
    public Result<Void> updateAccount(@PathVariable Long id, @Valid @RequestBody AccountUpdateRequest req) {
        accountService.updateAccount(id, req);
        return Result.ok();
    }

    @DeleteMapping("/accounts/{id}")
    public Result<Void> deleteAccount(@PathVariable Long id) {
        accountService.deleteAccount(id);
        return Result.ok();
    }

    @GetMapping("/categories")
    public Result<List<Category>> categories(@RequestParam(required = false) String type,
                                             @RequestParam(defaultValue = "false") boolean includeArchived) {
        return Result.ok(categoryService.listCategories(type, includeArchived));
    }

    @PostMapping("/categories")
    public Result<Long> createCategory(@Valid @RequestBody CategoryCreateRequest req) {
        return Result.ok(categoryService.createCategory(req));
    }

    @PutMapping("/categories/{id}")
    public Result<Void> updateCategory(@PathVariable Long id, @Valid @RequestBody CategoryUpdateRequest req) {
        categoryService.updateCategory(id, req);
        return Result.ok();
    }

    @DeleteMapping("/categories/{id}")
    public Result<Void> deleteCategory(@PathVariable Long id) {
        categoryService.deleteCategory(id);
        return Result.ok();
    }
}
