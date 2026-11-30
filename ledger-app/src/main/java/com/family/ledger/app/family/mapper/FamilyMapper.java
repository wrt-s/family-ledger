package com.family.ledger.app.family.mapper;

import com.baomidou.mybatisplus.annotation.InterceptorIgnore;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.family.ledger.app.family.entity.Family;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

@Mapper
public interface FamilyMapper extends BaseMapper<Family> {

    /** 按邀请码查家庭：建租户前调用，绕过租户插件 */
    @InterceptorIgnore(tenantLine = "true")
    @Select("SELECT * FROM family WHERE invite_code = #{code} AND deleted = 0")
    Family findByInviteCode(@Param("code") String code);

    /**
     * 创建家庭：此时尚无 familyId，必须绕过租户插件。
     * family_id 在 SQL 中直接用生成的主键回填，保证该行归属自身。
     */
    @InterceptorIgnore(tenantLine = "true")
    @Insert("<script>" +
            "INSERT INTO family (id, family_id, name, invite_code, owner_id, created_at, updated_at, deleted) " +
            "VALUES (#{f.id}, #{f.id}, #{f.name}, #{f.inviteCode}, #{f.ownerId}, NOW(), NOW(), 0)" +
            "</script>")
    int insertFamily(@Param("f") Family family);

    /** 加入家庭时锁行，保证成员上限校验与插入原子 */
    @Select("SELECT * FROM family WHERE id = #{id} AND deleted = 0 FOR UPDATE")
    Family lockById(@Param("id") Long id);

    @InterceptorIgnore(tenantLine = "true")
    @Select("SELECT * FROM family WHERE id = #{id} AND deleted = 0")
    Family findByIdIgnoreTenant(@Param("id") Long id);

    @InterceptorIgnore(tenantLine = "true")
    @Update("UPDATE family SET owner_id = #{ownerId}, updated_at = NOW() WHERE id = #{id} AND deleted = 0")
    int updateOwner(@Param("id") Long id, @Param("ownerId") Long ownerId);

    @InterceptorIgnore(tenantLine = "true")
    @Update("UPDATE family SET invite_code = #{code}, updated_at = NOW() WHERE id = #{id} AND deleted = 0")
    int updateInviteCode(@Param("id") Long id, @Param("code") String code);

    /** 解散家庭：逻辑删除家庭行 */
    @InterceptorIgnore(tenantLine = "true")
    @Update("UPDATE family SET deleted = 1, updated_at = NOW() WHERE id = #{id}")
    int softDelete(@Param("id") Long id);
}
