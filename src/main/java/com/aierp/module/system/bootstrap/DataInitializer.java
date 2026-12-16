package com.aierp.module.system.bootstrap;

import com.aierp.module.system.entity.SysOrg;
import com.aierp.module.system.entity.SysRole;
import com.aierp.module.system.entity.SysRolePerm;
import com.aierp.module.system.entity.SysUser;
import com.aierp.module.system.entity.SysUserRole;
import com.aierp.module.system.mapper.SysOrgMapper;
import com.aierp.module.system.mapper.SysRoleMapper;
import com.aierp.module.system.mapper.SysRolePermMapper;
import com.aierp.module.system.mapper.SysUserMapper;
import com.aierp.module.system.mapper.SysUserRoleMapper;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.util.List;

/**
 * 首次启动初始化：默认组织、ADMIN/OPERATOR 角色、admin 账号
 */
@Component
public class DataInitializer implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(DataInitializer.class);

    private final SysUserMapper userMapper;
    private final SysRoleMapper roleMapper;
    private final SysRolePermMapper rolePermMapper;
    private final SysUserRoleMapper userRoleMapper;
    private final SysOrgMapper orgMapper;
    private final PasswordEncoder passwordEncoder;
    private final String adminUsername;
    private final String adminInitialPassword;

    public DataInitializer(SysUserMapper userMapper, SysRoleMapper roleMapper,
                           SysRolePermMapper rolePermMapper, SysUserRoleMapper userRoleMapper,
                           SysOrgMapper orgMapper, PasswordEncoder passwordEncoder,
                           @Value("${aierp.bootstrap.admin-username:admin}") String adminUsername,
                           @Value("${aierp.bootstrap.admin-password:}") String adminInitialPassword) {
        this.userMapper = userMapper;
        this.roleMapper = roleMapper;
        this.rolePermMapper = rolePermMapper;
        this.userRoleMapper = userRoleMapper;
        this.orgMapper = orgMapper;
        this.passwordEncoder = passwordEncoder;
        this.adminUsername = adminUsername;
        this.adminInitialPassword = adminInitialPassword;
    }

    @Override
    @Transactional
    public void run(String... args) {
        if (userMapper.selectCount(new LambdaQueryWrapper<>()) > 0) {
            return;
        }
        log.info("检测到空系统，执行初始化数据...");

        SysOrg hq = new SysOrg();
        hq.setOrgCode("HQ");
        hq.setOrgName("总公司");
        hq.setOrgType(1);
        hq.setStatus(1);
        orgMapper.insert(hq);
        hq.setPath("/" + hq.getId());
        orgMapper.updateById(hq);

        SysRole adminRole = newRole("ADMIN", "系统管理员", 1, "拥有全部权限");
        roleMapper.insert(adminRole);

        SysRole opRole = newRole("OPERATOR", "业务操作员", 2, "日常业务处理");
        roleMapper.insert(opRole);

        // OPERATOR 默认权限点：C03 统一编码（common/security/Permissions 目录）
        List<String> operatorPerms = List.of(
                "purchase:*", "sale:*",
                "inventory:read", "inventory:write",
                "finance:read", "finance:write", "finance:approve",
                "base:read", "base:write",
                "event:read", "event:write", "report:read", "ai:use", "viewpref:use", "module:manage");
        for (String perm : operatorPerms) {
            SysRolePerm p = new SysRolePerm();
            p.setRoleId(opRole.getId());
            p.setPermCode(perm);
            rolePermMapper.insert(p);
        }
        SysRolePerm adminPerm = new SysRolePerm();
        adminPerm.setRoleId(adminRole.getId());
        adminPerm.setPermCode("*");
        rolePermMapper.insert(adminPerm);

        SysUser admin = new SysUser();
        admin.setUsername(adminUsername);
        String effectivePassword;
        if (adminInitialPassword == null || adminInitialPassword.trim().isEmpty()) {
            effectivePassword = randomPassword();
        } else {
            effectivePassword = adminInitialPassword;
        }
        admin.setPasswordHash(passwordEncoder.encode(effectivePassword));
        admin.setRealName("系统管理员");
        admin.setOrgId(hq.getId());
        admin.setStatus(1);
        // A05：一次性凭据，首次登录必须改密
        admin.setMustChangePassword(1);
        userMapper.insert(admin);

        SysUserRole link = new SysUserRole();
        link.setUserId(admin.getId());
        link.setRoleId(adminRole.getId());
        userRoleMapper.insert(link);

        if (adminInitialPassword != null && !adminInitialPassword.trim().isEmpty()) {
            log.warn("初始化完成：管理员 {} 使用部署方提供的初始密码，必须在首次登录后立即修改", adminUsername);
        } else {
            log.warn("================ 一次性管理员凭据（仅显示一次，请立即保存） ================");
            log.warn("  用户名: {}", adminUsername);
            log.warn("  初始密码: {}", effectivePassword);
            log.warn("  该密码仅用于首次登录，系统会强制要求立即修改。");
            log.warn("=======================================================================");
        }
    }

    /** 生成 20 位随机一次性密码（含大小写/数字/符号，剔除易混淆字符） */
    private String randomPassword() {
        final String upper = "ABCDEFGHJKLMNPQRSTUVWXYZ";
        final String lower = "abcdefghijkmnopqrstuvwxyz";
        final String digit = "23456789";
        final String symbol = "!@#$%^&*";
        final String all = upper + lower + digit + symbol;
        SecureRandom rnd = new SecureRandom();
        StringBuilder sb = new StringBuilder(20);
        // 前 4 位各取一类，保证复杂度
        for (String pool : List.of(upper, lower, digit, symbol)) {
            sb.append(pool.charAt(rnd.nextInt(pool.length())));
        }
        for (int i = 4; i < 20; i++) {
            sb.append(all.charAt(rnd.nextInt(all.length())));
        }
        return sb.toString();
    }

    private SysRole newRole(String code, String name, int dataScope, String remark) {
        SysRole role = new SysRole();
        role.setRoleCode(code);
        role.setRoleName(name);
        role.setDataScope(dataScope);
        role.setStatus(1);
        role.setRemark(remark);
        return role;
    }
}
