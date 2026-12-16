package com.aierp.module.system;

import com.aierp.common.exception.BizException;
import com.aierp.common.security.JwtUtil;
import com.aierp.module.system.entity.SysUser;
import com.aierp.module.system.mapper.SysRoleMapper;
import com.aierp.module.system.mapper.SysRolePermMapper;
import com.aierp.module.system.mapper.SysUserMapper;
import com.aierp.module.system.mapper.SysUserRoleMapper;
import com.aierp.module.system.service.AuditService;
import com.aierp.module.system.service.AuthService;
import com.aierp.module.system.service.TokenBlacklistService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AuthServiceTest {

    private SysUserMapper userMapper;
    private SysUserRoleMapper userRoleMapper;
    private SysRoleMapper roleMapper;
    private SysRolePermMapper rolePermMapper;
    private TokenBlacklistService tokenBlacklistService;
    private JwtUtil jwtUtil;
    private AuthService service;

    @BeforeEach
    void setUp() {
        userMapper = mock(SysUserMapper.class);
        userRoleMapper = mock(SysUserRoleMapper.class);
        roleMapper = mock(SysRoleMapper.class);
        rolePermMapper = mock(SysRolePermMapper.class);
        tokenBlacklistService = mock(TokenBlacklistService.class);
        jwtUtil = new JwtUtil("unit-test-signing-secret-at-least-32-bytes", 12, 7);
        service = new AuthService(userMapper, userRoleMapper, roleMapper, rolePermMapper,
                mock(org.springframework.security.crypto.password.PasswordEncoder.class), jwtUtil,
                mock(AuditService.class), tokenBlacklistService);
    }

    @Test
    void refreshConsumesTokenOnceAndIssuesReplacement() {
        SysUser user = new SysUser();
        user.setId(42L);
        user.setUsername("alice");
        user.setStatus(1);
        user.setMustChangePassword(0);
        when(tokenBlacklistService.consume(anyString(), any(LocalDateTime.class))).thenReturn(true);
        when(userMapper.selectById(42L)).thenReturn(user);
        when(userRoleMapper.selectList(any())).thenReturn(List.of());
        when(roleMapper.selectBatchIds(any())).thenReturn(List.of());
        when(rolePermMapper.selectList(any())).thenReturn(List.of());

        String refreshToken = jwtUtil.createRefreshToken(42L);

        assertNotNull(service.refresh(refreshToken).getAccessToken());
        verify(tokenBlacklistService).consume(anyString(), any(LocalDateTime.class));
    }

    @Test
    void refreshRejectsAlreadyConsumedTokenBeforeLoadingUser() {
        when(tokenBlacklistService.consume(anyString(), any(LocalDateTime.class))).thenReturn(false);
        String refreshToken = jwtUtil.createRefreshToken(42L);

        assertThrows(BizException.class, () -> service.refresh(refreshToken));
        verify(userMapper, never()).selectById(42L);
    }
}
