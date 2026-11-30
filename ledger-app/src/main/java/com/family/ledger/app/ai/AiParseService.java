package com.family.ledger.app.ai;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.family.ledger.api.ai.ParseDraftVO;
import com.family.ledger.app.ledger.entity.Account;
import com.family.ledger.app.ledger.entity.Category;
import com.family.ledger.app.ledger.mapper.AccountMapper;
import com.family.ledger.app.ledger.mapper.CategoryMapper;
import com.family.ledger.common.BizException;
import com.family.ledger.common.ResultCode;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * 智能记账：把文字或小票图片解析成账单草稿，人工确认后走 /api/transactions 入库。
 *
 * 文字解析双通道：
 * 1. 配了 DEEPSEEK_API_KEY → 调大模型，支持收支/转账、真实分类账户 ID 注入；
 * 2. 未配 Key → 本地规则解析降级（金额/日期/转账/关键词分类），保证基础可用。
 *
 * 小票解析：视觉模型直出 JSON（deepseek-flash 支持图片）。图片无法本地降级，
 * 没配 Key 时明确返回 AI_NOT_CONFIGURED，让前端提示用户。
 *
 * 设计要点：只解析不写库；模型输出的分类/账户 ID 必须二次校验；金额单位为分。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AiParseService {

    private final CategoryMapper categoryMapper;
    private final AccountMapper accountMapper;
    private final ObjectMapper objectMapper;
    private final RestClient.Builder restClientBuilder;

    @Value("${deepseek.api-key:}")
    private String apiKey;
    @Value("${deepseek.base-url:https://api.deepseek.com}")
    private String baseUrl;
    @Value("${deepseek.model:deepseek-flash}")
    private String model;
    @Value("${deepseek.vision-model:}")
    private String visionModel;
    @Value("${deepseek.timeout-seconds:30}")
    private int timeoutSeconds;

    public ParseDraftVO parse(String text) {
        List<Category> categories = categoryMapper.selectList(null);
        List<Account> accounts = accountMapper.selectList(null);
        if (apiKey == null || apiKey.isBlank()) {
            // 未配置大模型：本地规则解析降级，不再直接报错
            return parseLocal(text, categories, accounts);
        }
        try {
            String systemPrompt = buildPrompt(categories, accounts);
            String content = callModel(systemPrompt, text);
            return toDraft(content, categories, accounts, text);
        } catch (BizException e) {
            // 模型调用失败也降级到本地，保住核心可用性
            log.warn("大模型解析失败，降级到本地规则: {}", e.getMessage());
            ParseDraftVO vo = parseLocal(text, categories, accounts);
            vo.getWarnings().add("大模型解析失败，已用本地规则解析，请仔细核对");
            return vo;
        }
    }

    /** 构造提示词：注入真实分类/账户 ID，要求输出严格 JSON，支持转账 */
    private String buildPrompt(List<Category> categories, List<Account> accounts) {
        String expenseCats = joinCats(categories, "EXPENSE");
        String incomeCats = joinCats(categories, "INCOME");
        String accList = accounts.stream()
                .map(a -> a.getId() + "=" + a.getName())
                .collect(Collectors.joining(", "));
        String today = LocalDate.now().toString();
        String yesterday = LocalDate.now().minusDays(1).toString();

        return """
                你是家庭记账助手。把用户的一句话解析成账单草稿，只输出 JSON，不要任何解释文字。
                今天是 %s，昨天是 %s。

                该家庭现有分类（只能从中选，禁止编造新分类）：
                支出分类：%s
                收入分类：%s
                账户：%s

                解析规则：
                - amountCent：金额，单位「分」，必须是整数。"35块"=3500，"35块5"=3505，"3.5元"=350
                - type：EXPENSE(支出) / INCOME(收入) / TRANSFER(账户间转账)
                - 判断转账：出现"从X转到Y""X转Y""还款到Y""转给Y"且 X、Y 都是账户名时，type=TRANSFER，
                  accountId=转出账户，toAccountId=转入账户，categoryId=null
                - categoryId：非转账时，从上面对应类型的分类里选最匹配的一个 id；无法确定填 null
                - accountId：用户明确提到账户才填对应 id，没提就填 null
                - toAccountId：仅 TRANSFER 时填转入账户 id，其余填 null
                - occurredDate：yyyy-MM-dd。"今天"=%s，"昨天"=%s，没提日期就用今天
                - remark：简短备注，例如"火锅""打车""超市"
                - confidence：把握程度 0-100 整数。金额或分类靠猜的低于 70

                只输出这个 JSON 结构（字段齐全）：
                {"amountCent":0,"type":"EXPENSE","categoryId":null,"accountId":null,"toAccountId":null,"occurredDate":"%s","remark":"","confidence":80}
                """.formatted(today, yesterday,
                expenseCats.isBlank() ? "无" : expenseCats,
                incomeCats.isBlank() ? "无" : incomeCats,
                accList.isBlank() ? "无" : accList,
                today, yesterday, today);
    }

    private String joinCats(List<Category> cats, String type) {
        return cats.stream()
                .filter(c -> type.equals(c.getType()))
                .map(c -> c.getId() + "=" + c.getName())
                .collect(Collectors.joining(", "));
    }

    /** 调用 DeepSeek chat/completions，强制 JSON 输出 */
    private String callModel(String systemPrompt, String userText) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("model", model);
        body.put("messages", List.of(
                Map.of("role", "system", "content", systemPrompt),
                Map.of("role", "user", "content", userText)
        ));
        body.put("response_format", Map.of("type", "json_object"));
        body.put("temperature", 0.1);
        return postChat(body);
    }

    /* ==================== 小票记账（视觉模型直出 JSON） ==================== */

    /**
     * 小票记账：把图片交给视觉模型识别成草稿。
     * 与文字解析不同——图片无法用本地规则降级，所以没配 Key 时直接提示，不假装成功。
     */
    public ParseDraftVO parseImage(String imageBase64, String remark) {
        if (apiKey == null || apiKey.isBlank()) {
            throw new BizException(ResultCode.AI_NOT_CONFIGURED);
        }
        String dataUrl = normalizeImage(imageBase64);
        List<Category> categories = categoryMapper.selectList(null);
        List<Account> accounts = accountMapper.selectList(null);
        try {
            String systemPrompt = buildVisionPrompt(categories, accounts);
            String content = callVisionModel(systemPrompt, dataUrl);
            String rawText = (remark == null || remark.isBlank()) ? "小票图片" : "小票图片：" + remark;
            ParseDraftVO vo = toDraft(content, categories, accounts, rawText);
            vo.getWarnings().add(0, "小票由图片识别，请重点核对金额与商户");
            return vo;
        } catch (Exception e) {
            log.warn("小票识别失败: {}", e.getMessage());
            throw new BizException(ResultCode.AI_PARSE_FAILED);
        }
    }

    /** 规范化图片为 data URL，并做体积校验，避免打爆请求体。 */
    private String normalizeImage(String image) {
        if (image == null || image.isBlank()) {
            throw new BizException(ResultCode.PARAM_ERROR);
        }
        String s = image.trim();
        if (!s.startsWith("data:")) {
            s = "data:image/jpeg;base64," + s;
        }
        // 去掉前缀后的 base64 长度，超过约 8MB 原图直接拒绝
        int comma = s.indexOf(',');
        String pure = comma > 0 ? s.substring(comma + 1) : s;
        if (pure.length() > 8 * 1024 * 1024) {
            throw new BizException(1001, "图片过大，请压缩后再上传（上限约 6MB）");
        }
        return s;
    }

    /** 视觉模型提示词：复用真实分类/账户 ID，强调识别小票的金额、商户、日期。 */
    private String buildVisionPrompt(List<Category> categories, List<Account> accounts) {
        String expenseCats = joinCats(categories, "EXPENSE");
        String incomeCats = joinCats(categories, "INCOME");
        String accList = accounts.stream()
                .map(a -> a.getId() + "=" + a.getName())
                .collect(Collectors.joining(", "));
        String today = LocalDate.now().toString();
        String yesterday = LocalDate.now().minusDays(1).toString();

        return """
                你是家庭记账助手。用户上传一张购物小票的照片，请把小票内容解析成账单草稿，只输出 JSON，不要任何解释文字。
                今天是 %s，昨天是 %s。

                该家庭现有分类（只能从中选，禁止编造新分类）：
                支出分类：%s
                收入分类：%s
                账户：%s

                识别规则：
                - amountCent：小票上的「合计 / 实付 / 总计」金额，单位「分」，必须是整数。注意排除找零、优惠折扣行，取最终实付金额。
                - type：小票几乎都是 EXPENSE(支出)；退货小票才是 INCOME(收入)。
                - categoryId：根据小票上的商品/商户名，从上面支出分类里选最匹配的一个 id；无法确定填 null。
                - accountId：小票上若写了支付方式（如微信、支付宝、某银行卡）且能对应上面账户，填其 id；否则 null。
                - toAccountId：小票不涉及转账，一律 null。
                - occurredDate：小票上的日期 yyyy-MM-dd；看不清用今天。注意小票日期格式可能是 2026-11-24 或 2026/11/24。
                - remark：商户名 + 主要商品，简短，例如"永辉超市""星巴克咖啡"。
                - confidence：金额清晰且商户明确给 80 以上；金额模糊、被遮挡或无法判断给 60 以下。

                只输出这个 JSON 结构（字段齐全）：
                {"amountCent":0,"type":"EXPENSE","categoryId":null,"accountId":null,"toAccountId":null,"occurredDate":"%s","remark":"","confidence":80}
                """.formatted(today, yesterday,
                expenseCats.isBlank() ? "无" : expenseCats,
                incomeCats.isBlank() ? "无" : incomeCats,
                accList.isBlank() ? "无" : accList,
                today);
    }

    /** 视觉模型调用：user.content 为 [文本块, 图片块] 的数组（OpenAI 兼容多模态格式）。 */
    private String callVisionModel(String systemPrompt, String dataUrl) {
        Map<String, Object> textBlock = new LinkedHashMap<>();
        textBlock.put("type", "text");
        textBlock.put("text", "请识别这张小票，按系统要求输出 JSON。");

        Map<String, Object> imageUrl = new LinkedHashMap<>();
        imageUrl.put("url", dataUrl);
        Map<String, Object> imageBlock = new LinkedHashMap<>();
        imageBlock.put("type", "image_url");
        imageBlock.put("image_url", imageUrl);

        Map<String, Object> body = new LinkedHashMap<>();
        String vm = (visionModel == null || visionModel.isBlank()) ? model : visionModel;
        body.put("model", vm);
        body.put("messages", List.of(
                Map.of("role", "system", "content", systemPrompt),
                Map.of("role", "user", "content", List.of(textBlock, imageBlock))
        ));
        body.put("response_format", Map.of("type", "json_object"));
        body.put("temperature", 0.1);
        return postChat(body);
    }

    /** 通用 chat/completions 调用，文本与图片共用。 */
    private String postChat(Map<String, Object> body) {
        try {
            org.springframework.http.client.SimpleClientHttpRequestFactory factory =
                    new org.springframework.http.client.SimpleClientHttpRequestFactory();
            factory.setConnectTimeout(timeoutSeconds * 1000);
            factory.setReadTimeout(timeoutSeconds * 1000);
            RestClient client = restClientBuilder.requestFactory(factory).build();
            String resp = client.post()
                    .uri(baseUrl + "/chat/completions")
                    .header("Authorization", "Bearer " + apiKey)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(body)
                    .retrieve()
                    .body(String.class);
            JsonNode root = objectMapper.readTree(resp);
            String content = root.path("choices").path(0).path("message").path("content").asText();
            if (content == null || content.isBlank()) {
                throw new IllegalStateException("模型返回内容为空");
            }
            return content;
        } catch (Exception e) {
            log.warn("调用大模型失败: {}", e.getMessage());
            throw new BizException(ResultCode.AI_PARSE_FAILED);
        }
    }

    /** 把模型 JSON 转成草稿，并校验分类/账户 ID 的合法性 */
    private ParseDraftVO toDraft(String content, List<Category> categories,
                                 List<Account> accounts, String rawText) {
        try {
            JsonNode n = objectMapper.readTree(content);
            ParseDraftVO vo = new ParseDraftVO();
            List<String> warnings = new ArrayList<>();

            long amount = n.path("amountCent").asLong(0);
            vo.setAmountCent(amount <= 0 ? null : amount);
            if (amount <= 0) warnings.add("未识别到金额，请手动填写");

            String type = n.path("type").asText("EXPENSE").toUpperCase();
            if (!List.of("EXPENSE", "INCOME", "TRANSFER").contains(type)) {
                type = "EXPENSE";
                warnings.add("账单类型无法识别，已默认支出");
            }
            vo.setType(type);

            Map<Long, Category> catMap = categories.stream()
                    .collect(Collectors.toMap(Category::getId, c -> c, (a, b) -> a));
            Map<Long, Account> accMap = accounts.stream()
                    .collect(Collectors.toMap(Account::getId, a -> a, (a, b) -> a));

            if ("TRANSFER".equals(type)) {
                Long fromId = validId(n, "accountId", accMap.keySet());
                Long toId = validId(n, "toAccountId", accMap.keySet());
                vo.setAccountId(fromId);
                vo.setAccountName(fromId == null ? null : accMap.get(fromId).getName());
                vo.setToAccountId(toId);
                vo.setToAccountName(toId == null ? null : accMap.get(toId).getName());
                if (fromId == null) warnings.add("未识别到转出账户，请手动选择");
                if (toId == null) warnings.add("未识别到转入账户，请手动选择");
                else if (fromId != null && fromId.equals(toId)) {
                    vo.setToAccountId(null);
                    vo.setToAccountName(null);
                    warnings.add("转出与转入账户相同，请修正");
                }
            } else {
                Long catId = validId(n, "categoryId", catMap.keySet());
                boolean typeMatch = catId != null && type.equals(catMap.get(catId).getType());
                if (typeMatch) {
                    vo.setCategoryId(catId);
                    vo.setCategoryName(catMap.get(catId).getName());
                } else {
                    warnings.add("未匹配到分类，请手动选择");
                }
                Long accId = validId(n, "accountId", accMap.keySet());
                vo.setAccountId(accId);
                vo.setAccountName(accId == null ? null : accMap.get(accId).getName());
                if (accId == null) warnings.add("未识别到账户，请手动选择");
            }

            String dateStr = n.path("occurredDate").asText("");
            vo.setOccurredDate(parseDateSafe(dateStr, warnings));
            String remark = n.path("remark").asText("");
            vo.setRemark(remark.isBlank() ? null : remark);
            vo.setConfidence(n.path("confidence").asInt(70));
            vo.setRawText(rawText);
            vo.setWarnings(warnings);
            vo.setSource("AI");
            return vo;
        } catch (Exception e) {
            log.warn("解析模型输出失败: {}", e.getMessage());
            throw new BizException(ResultCode.AI_PARSE_FAILED);
        }
    }

    private Long validId(JsonNode n, String field, Set<Long> validIds) {
        JsonNode node = n.get(field);
        if (node == null || node.isNull()) return null;
        long id = node.asLong(-1);
        return id > 0 && validIds.contains(id) ? id : null;
    }

    /* ==================== 本地规则解析（无 Key 降级） ==================== */

    private static final Pattern AMOUNT_PATTERN = Pattern.compile(
            "(\\d+(?:\\.\\d{1,2})?)\\s*(?:元|块|块钱|RMB|¥)?");

    /**
     * 无大模型时的本地规则解析：
     * - 金额：抓第一个数字（支持"35块""35块5""3.5元"）
     * - 转账：含"转"且能匹配两个账户名 → TRANSFER
     * - 收入：含"工资/收入/奖金/收到/报销" → INCOME
     * - 日期：今天/昨天/前天/yyyy-MM-dd/MM月dd日
     * - 分类：按关键词在真实分类名里匹配
     */
    private ParseDraftVO parseLocal(String text, List<Category> categories, List<Account> accounts) {
        ParseDraftVO vo = new ParseDraftVO();
        List<String> warnings = new ArrayList<>();
        vo.setRawText(text);
        String s = text == null ? "" : text.trim();

        long amountCent = extractAmountCent(s);
        vo.setAmountCent(amountCent > 0 ? amountCent : null);
        if (amountCent <= 0) warnings.add("未识别到金额，请手动填写");

        // 转账识别：找两个不同账户名
        List<Account> mentionedAccounts = accounts.stream()
                .filter(a -> a.getName() != null && s.contains(a.getName()))
                .toList();
        String type = "EXPENSE";
        Long fromId = null, toId = null;
        if (s.contains("转") && mentionedAccounts.size() >= 2) {
            type = "TRANSFER";
            int fromPos = s.indexOf(mentionedAccounts.get(0).getName());
            int toPos = s.indexOf(mentionedAccounts.get(1).getName());
            Account from = fromPos < toPos ? mentionedAccounts.get(0) : mentionedAccounts.get(1);
            Account to = fromPos < toPos ? mentionedAccounts.get(1) : mentionedAccounts.get(0);
            fromId = from.getId();
            toId = to.getId();
        } else if (containsAny(s, "工资", "收入", "奖金", "收到", "报销", "入账")) {
            type = "INCOME";
        }
        vo.setType(type);

        if ("TRANSFER".equals(type)) {
            final Long finalFromId = fromId;
            final Long finalToId = toId;
            vo.setAccountId(fromId);
            vo.setAccountName(accounts.stream().filter(a -> a.getId().equals(finalFromId)).findFirst()
                    .map(Account::getName).orElse(null));
            vo.setToAccountId(toId);
            vo.setToAccountName(accounts.stream().filter(a -> a.getId().equals(finalToId)).findFirst()
                    .map(Account::getName).orElse(null));
        } else {
            Long accId = mentionedAccounts.isEmpty() ? null : mentionedAccounts.get(0).getId();
            vo.setAccountId(accId);
            vo.setAccountName(accId == null ? null : mentionedAccounts.get(0).getName());
            if (accId == null) warnings.add("未识别到账户，请手动选择");

            Category matched = matchCategory(s, categories, type);
            vo.setCategoryId(matched == null ? null : matched.getId());
            vo.setCategoryName(matched == null ? null : matched.getName());
            if (matched == null) warnings.add("未匹配到分类，请手动选择");
        }

        vo.setOccurredDate(parseLocalDate(s, warnings));
        vo.setRemark(s.length() > 40 ? s.substring(0, 40) : s);
        vo.setConfidence(amountCent > 0 ? 60 : 30); // 本地规则置信度偏低，提示核对
        warnings.add("当前使用本地规则解析（未配置大模型），请核对金额与分类");
        vo.setWarnings(warnings);
        vo.setSource("LOCAL");
        return vo;
    }

    private long extractAmountCent(String s) {
        Matcher m = AMOUNT_PATTERN.matcher(s);
        if (!m.find()) return 0;
        String num = m.group(1);
        // "35块5"：整数后跟单个数字且无"元/块"，视为角
        int end = m.end();
        if (end < s.length() && !num.contains(".") && Character.isDigit(s.charAt(end))) {
            num = num + "." + s.charAt(end);
        }
        try {
            return new BigDecimal(num).multiply(BigDecimal.valueOf(100)).longValue();
        } catch (Exception e) {
            return 0;
        }
    }

    private Category matchCategory(String s, List<Category> categories, String type) {
        return categories.stream()
                .filter(c -> type.equals(c.getType()) && c.getName() != null)
                .filter(c -> s.contains(c.getName()) || c.getName().contains(s))
                .findFirst().orElse(null);
    }

    private boolean containsAny(String s, String... keywords) {
        return Arrays.stream(keywords).anyMatch(s::contains);
    }

    private LocalDate parseLocalDate(String s, List<String> warnings) {
        if (s.contains("前天")) return LocalDate.now().minusDays(2);
        if (s.contains("昨天")) return LocalDate.now().minusDays(1);
        if (s.contains("今天")) return LocalDate.now();
        java.util.regex.Matcher m = Pattern.compile("(\\d{4})-(\\d{1,2})-(\\d{1,2})").matcher(s);
        if (m.find()) {
            try {
                return LocalDate.of(Integer.parseInt(m.group(1)), Integer.parseInt(m.group(2)), Integer.parseInt(m.group(3)));
            } catch (Exception ignored) { }
        }
        return parseDateSafe("", warnings);
    }

    private LocalDate parseDateSafe(String dateStr, List<String> warnings) {
        try {
            return LocalDate.parse(dateStr);
        } catch (DateTimeParseException | NullPointerException e) {
            warnings.add("日期识别失败，已默认今天");
            return LocalDate.now();
        }
    }
}
