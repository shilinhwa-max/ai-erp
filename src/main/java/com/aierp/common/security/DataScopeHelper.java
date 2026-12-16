package com.aierp.common.security;

import com.aierp.module.system.entity.SysRole;
import com.aierp.module.system.entity.SysUser;
import com.aierp.module.system.entity.SysUserRole;
import com.aierp.module.system.mapper.SysRoleMapper;
import com.aierp.module.system.mapper.SysUserMapper;
import com.aierp.module.system.mapper.SysUserRoleMapper;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * 数据域解析（docs/04 §5）：角色 data_scope 取最宽松（数值最小）。
 * 1 全部 / 2 本部门（dept_id 下用户） / 3 本人（create_by）。
 */
@Component
public class DataScopeHelper {

    private final SysUserMapper userMapper;
    private final SysUserRoleMapper userRoleMapper;
    private final SysRoleMapper roleMapper;

    public DataScopeHelper(SysUserMapper userMapper, SysUserRoleMapper userRoleMapper, SysRoleMapper roleMapper) {
        this.userMapper = userMapper;
        this.userRoleMapper = userRoleMapper;
        this.roleMapper = roleMapper;
    }

    public DataScope resolve(Long userId) {
        if (userId == null) {
            return new DataScope(3, null, null);
        }
        SysUser user = userMapper.selectById(userId);
        Long deptId = user == null ? null : user.getDeptId();
        List<Long> roleIds = userRoleMapper.selectList(new LambdaQueryWrapper<SysUserRole>()
                        .eq(SysUserRole::getUserId, userId))
                .stream().map(SysUserRole::getRoleId).toList();
        if (roleIds.isEmpty()) {
            return new DataScope(3, userId, deptId);
        }
        int scope = roleMapper.selectBatchIds(roleIds).stream()
                .map(SysRole::getDataScope).filter(s -> s != null)
                .min(Integer::compareTo).orElse(3);
        return new DataScope(scope, userId, deptId);
    }

    /**
     * 为 LambdaQueryWrapper 追加数据域条件（create_by 列）。
     */
    public <T> void applyDataScope(com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<T> wrapper,
                                   com.baomidou.mybatisplus.core.toolkit.support.SFunction<T, ?> createByColumn) {
        DataScope scope = resolve(CurrentUser.id());
        if (scope.scope() == 3) {
            if (scope.userId() == null) {
                wrapper.apply("1 = 0");
            } else {
                wrapper.eq(createByColumn, scope.userId());
            }
        } else if (scope.scope() == 2) {
            if (scope.deptId() == null) {
                wrapper.apply("1 = 0");
            } else {
                wrapper.inSql(createByColumn, "SELECT id FROM sys_user WHERE dept_id = "
                        + scope.deptId() + " AND is_deleted = 0");
            }
        }
    }

    public record DataScope(int scope, Long userId, Long deptId) {
    }
}
