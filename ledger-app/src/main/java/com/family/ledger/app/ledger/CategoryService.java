package com.family.ledger.app.ledger;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.family.ledger.api.ledger.CategoryCreateRequest;
import com.family.ledger.api.ledger.CategoryUpdateRequest;
import com.family.ledger.app.ledger.entity.Category;
import com.family.ledger.app.ledger.mapper.CategoryMapper;
import com.family.ledger.common.AccessGuard;
import com.family.ledger.common.BizException;
import com.family.ledger.common.ResultCode;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/** 收支分类：按类型列出、新建、改名/图标、归档、删除。 */
@Service
@RequiredArgsConstructor
public class CategoryService {

    private final CategoryMapper categoryMapper;

    /** includeArchived=false 时隐藏归档分类 */
    public List<Category> listCategories(String type, boolean includeArchived) {
        AccessGuard.requireFamily();
        return categoryMapper.selectList(new LambdaQueryWrapper<Category>()
                .eq(type != null, Category::getType, type)
                .eq(!includeArchived, Category::getArchived, 0)
                .orderByAsc(Category::getSortOrder));
    }

    public Long createCategory(CategoryCreateRequest req) {
        Long familyId = AccessGuard.requireFamily();
        Category c = new Category();
        c.setFamilyId(familyId);
        c.setName(req.getName());
        c.setType(req.getType());
        c.setIcon(req.getIcon());
        c.setSortOrder(req.getSort() == null ? 0 : req.getSort());
        c.setBuiltIn(0);
        c.setArchived(0);
        c.setDeleted(0);
        categoryMapper.insert(c);
        return c.getId();
    }

    public void updateCategory(Long id, CategoryUpdateRequest req) {
        AccessGuard.requireManager();
        Category c = categoryMapper.selectById(id);
        if (c == null) {
            throw new BizException(ResultCode.CATEGORY_NOT_FOUND);
        }
        if (req.getName() != null && !req.getName().isBlank()) {
            c.setName(req.getName().trim());
        }
        if (req.getIcon() != null) {
            c.setIcon(req.getIcon());
        }
        if (req.getSort() != null) {
            c.setSortOrder(req.getSort());
        }
        if (req.getArchived() != null) {
            c.setArchived(req.getArchived() ? 1 : 0);
        }
        categoryMapper.updateById(c);
    }

    /**
     * 删除分类：系统预置不可删；被账单或预算引用的不可删，请先归档。
     */
    @Transactional(rollbackFor = Exception.class)
    public void deleteCategory(Long id) {
        AccessGuard.requireManager();
        Category c = categoryMapper.selectById(id);
        if (c == null) {
            throw new BizException(ResultCode.CATEGORY_NOT_FOUND);
        }
        if (c.getBuiltIn() != null && c.getBuiltIn() == 1) {
            throw new BizException(ResultCode.BUILT_IN_FORBIDDEN);
        }
        if (categoryMapper.countTransactions(id) > 0 || categoryMapper.countBudgets(id) > 0) {
            throw new BizException(ResultCode.RESOURCE_IN_USE);
        }
        categoryMapper.deleteById(id);
    }
}
