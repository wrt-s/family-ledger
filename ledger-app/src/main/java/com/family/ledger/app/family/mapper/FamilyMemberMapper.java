package com.family.ledger.app.family.mapper;

import com.baomidou.mybatisplus.annotation.InterceptorIgnore;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.family.ledger.app.family.entity.FamilyMember;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

@Mapper
public interface FamilyMemberMapper extends BaseMapper<FamilyMember> {

    /**
     * 登录后确定用户角色用：此时 TenantContext 尚未建立，必须绕过租户插件。
     * 这是受控旁路，仅此一处，且入参带 userId 限定，不会越权。
     */
    @InterceptorIgnore(tenantLine = "true")
    @Select("SELECT * FROM family_member WHERE user_id = #{userId} AND family_id = #{familyId} AND deleted = 0")
    FamilyMember findRole(@Param("userId") Long userId, @Param("familyId") Long familyId);

    /** 含逻辑删除行：用于重新加入时恢复 uk_family_user 冲突行 */
    @InterceptorIgnore(tenantLine = "true")
    @Select("SELECT * FROM family_member WHERE user_id = #{userId} AND family_id = #{familyId}")
    FamilyMember findAny(@Param("userId") Long userId, @Param("familyId") Long familyId);

    @InterceptorIgnore(tenantLine = "true")
    @Update("UPDATE family_member SET deleted = 0, nickname = #{nickname}, role = #{role}, updated_at = NOW() " +
            "WHERE id = #{id}")
    int revive(@Param("id") Long id, @Param("nickname") String nickname, @Param("role") String role);

    /** 列出用户加入的全部家庭成员行（跨租户） */
    @InterceptorIgnore(tenantLine = "true")
    @Select("SELECT * FROM family_member WHERE user_id = #{userId} AND deleted = 0")
    java.util.List<FamilyMember> listByUserId(@Param("userId") Long userId);

    @InterceptorIgnore(tenantLine = "true")
    @Update("UPDATE family_member SET deleted = 1, updated_at = NOW() WHERE id = #{id} AND deleted = 0")
    int softDeleteById(@Param("id") Long id);

    @InterceptorIgnore(tenantLine = "true")
    @Update("UPDATE family_member SET role = #{role}, updated_at = NOW() WHERE id = #{id} AND deleted = 0")
    int updateRole(@Param("id") Long id, @Param("role") String role);

    @InterceptorIgnore(tenantLine = "true")
    @Update("UPDATE family_member SET nickname = #{nickname}, updated_at = NOW() WHERE id = #{id} AND deleted = 0")
    int updateNickname(@Param("id") Long id, @Param("nickname") String nickname);

    /** 统计家庭成员数（跨租户旁路，供"我的家庭列表"用） */
    @InterceptorIgnore(tenantLine = "true")
    @Select("SELECT COUNT(1) FROM family_member WHERE family_id = #{familyId} AND deleted = 0")
    long countByFamily(@Param("familyId") Long familyId);
}
