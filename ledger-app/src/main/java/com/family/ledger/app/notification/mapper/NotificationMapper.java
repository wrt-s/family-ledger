package com.family.ledger.app.notification.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.family.ledger.app.notification.entity.Notification;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Update;

@Mapper
public interface NotificationMapper extends BaseMapper<Notification> {

    /** 全部已读 */
    @Update("UPDATE notification SET read_flag = 1, updated_at = NOW() " +
            "WHERE family_id = #{familyId} AND user_id = #{userId} AND read_flag = 0 AND deleted = 0")
    int markAllRead(@Param("familyId") Long familyId, @Param("userId") Long userId);
}
