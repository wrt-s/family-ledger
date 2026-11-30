package com.family.ledger.app.ai;

import com.family.ledger.api.ai.ParseDraftVO;
import com.family.ledger.api.ai.ParseImageRequest;
import com.family.ledger.api.ai.ParseTextRequest;
import com.family.ledger.app.config.RateLimitService;
import com.family.ledger.common.AccessGuard;
import com.family.ledger.common.Result;
import com.family.ledger.common.TenantContext;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

/** 智能记账：只解析成草稿，不写库。用户确认后走 /api/transactions 入库。 */
@RestController
@RequestMapping("/api/ai")
@RequiredArgsConstructor
public class AiController {

    private final AiParseService aiParseService;
    private final RateLimitService rateLimitService;

    @PostMapping("/parse-text")
    public Result<ParseDraftVO> parseText(@Valid @RequestBody ParseTextRequest req) {
        AccessGuard.requireFamily();
        rateLimitService.check("ai:parse:" + TenantContext.getUserId(), 20, 60_000);
        return Result.ok(aiParseService.parse(req.getText()));
    }

    /** 小票记账：识别图片里的消费信息，生成草稿，不写库。无 Key 时明确告知，不降级。 */
    @PostMapping("/parse-image")
    public Result<ParseDraftVO> parseImage(@Valid @RequestBody ParseImageRequest req) {
        AccessGuard.requireFamily();
        rateLimitService.check("ai:image:" + TenantContext.getUserId(), 20, 60_000);
        return Result.ok(aiParseService.parseImage(req.getImage(), req.getRemark()));
    }
}
