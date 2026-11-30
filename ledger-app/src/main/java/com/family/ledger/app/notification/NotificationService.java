package com.family.ledger.app.notification;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.family.ledger.api.notification.NotificationVO;
import com.family.ledger.app.family.entity.FamilyMember;
import com.family.ledger.app.family.mapper.FamilyMemberMapper;
import com.family.ledger.app.notification.entity.Notification;
import com.family.ledger.app.notification.mapper.NotificationMapper;
import com.family.ledger.common.AccessGuard;
import com.family.ledger.common.TenantContext;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.stream.Collectors;

/** 站内通知：生成 + 查询 + 已读 */
@Slf4j
@Service
@RequiredArgsConstructor
public class NotificationService {

    private final NotificationMapper notificationMapper;
    private final FamilyMemberMapper memberMapper;

    /** 给指定用户发通知（供其它服务调用） */
    public void notify(Long familyId, Long userId, String type, String title, String content, String linkPage) {
        if (userId == null) return;
        try {
            Notification n = new Notification();
            n.setId(IdWorker.getId());
            n.setFamilyId(familyId);
            n.setUserId(userId);
            n.setType(type);
            n.setTitle(title);
            n.setContent(content);
            n.setLinkPage(linkPage);
            n.setReadFlag(0);
            n.setCreatedAt(LocalDateTime.now());
            n.setUpdatedAt(LocalDateTime.now());
            n.setDeleted(0);
            notificationMapper.insert(n);
        } catch (Exception e) {
            // 通知失败不能影响主业务
            log.warn("生成通知失败 userId={} title={}: {}", userId, title, e.getMessage());
        }
    }

    /** 给家庭所有管理员发通知 */
    public void notifyManagers(Long familyId, String type, String title, String content, String linkPage) {
        List<FamilyMember> managers = memberMapper.selectList(new LambdaQueryWrapper<FamilyMember>()
                        .eq(FamilyMember::getFamilyId, familyId)
                        .in(FamilyMember::getRole, "OWNER", "ADMIN"));
        for (FamilyMember m : managers) {
            notify(familyId, m.getUserId(), type, title, content, linkPage);
        }
    }

    /** 是否已有内容包含指定文本的通知（用于去重，如预算每月只提醒一次） */
    public Long countByContentLike(Long familyId, String contentPart) {
        return notificationMapper.selectCount(new LambdaQueryWrapper<Notification>()
                .eq(Notification::getFamilyId, familyId)
                .like(Notification::getContent, contentPart)
                .eq(Notification::getReadFlag, 0));
    }

    /** 我的通知列表（最近 50 条） */
    public List<NotificationVO> listMine() {
        Long familyId = AccessGuard.requireFamily();
        Long userId = TenantContext.getUserId();
        return notificationMapper.selectList(new LambdaQueryWrapper<Notification>()
                        .eq(Notification::getFamilyId, familyId)
                        .eq(Notification::getUserId, userId)
                        .orderByDesc(Notification::getCreatedAt)
                        .last("LIMIT 50"))
                .stream()
                .map(n -> new NotificationVO(
                        String.valueOf(n.getId()), n.getType(), n.getTitle(), n.getContent(),
                        n.getLinkPage(), n.getReadFlag() != null && n.getReadFlag() == 1,
                        n.getCreatedAt()))
                .toList();
    }

    /** 未读数量 */
    public int unreadCount() {
        Long familyId = AccessGuard.requireFamily();
        Long userId = TenantContext.getUserId();
        Long count = notificationMapper.selectCount(new LambdaQueryWrapper<Notification>()
                .eq(Notification::getFamilyId, familyId)
                .eq(Notification::getUserId, userId)
                .eq(Notification::getReadFlag, 0));
        return count == null ? 0 : count.intValue();
    }

    /** 全部标记已读 */
    @Transactional
    public void markAllRead() {
        Long familyId = AccessGuard.requireFamily();
        notificationMapper.markAllRead(familyId, TenantContext.getUserId());
    }

    /** 单条已读 */
    @Transactional
    public void markRead(String id) {
        Long familyId = AccessGuard.requireFamily();
        Notification n = notificationMapper.selectById(id);
        if (n == null || !familyId.equals(n.getFamilyId()) || !TenantContext.getUserId().equals(n.getUserId())) {
            return;
        }
        n.setReadFlag(1);
        n.setUpdatedAt(LocalDateTime.now());
        notificationMapper.updateById(n);
    }
}
