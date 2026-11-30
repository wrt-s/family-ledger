package com.family.ledger.app.config;

import com.family.ledger.common.BizException;
import com.family.ledger.common.ResultCode;
import org.springframework.stereotype.Component;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 简易滑动窗口限流（进程内）。覆盖注册/登录/加入/AI，防刷与撞库。
 * 多实例部署时可再换成 Redis 实现，接口保持不变。
 */
@Component
public class RateLimitService {

    private final Map<String, Deque<Long>> windows = new ConcurrentHashMap<>();

    public void check(String key, int maxRequests, long windowMillis) {
        long now = System.currentTimeMillis();
        Deque<Long> q = windows.computeIfAbsent(key, k -> new ArrayDeque<>());
        synchronized (q) {
            while (!q.isEmpty() && now - q.peekFirst() > windowMillis) {
                q.pollFirst();
            }
            if (q.size() >= maxRequests) {
                throw new BizException(ResultCode.TOO_MANY_REQUESTS);
            }
            q.addLast(now);
        }
    }
}
