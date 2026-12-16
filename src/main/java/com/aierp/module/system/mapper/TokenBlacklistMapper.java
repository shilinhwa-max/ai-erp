package com.aierp.module.system.mapper;

import com.aierp.module.system.entity.TokenBlacklistEntity;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface TokenBlacklistMapper extends BaseMapper<TokenBlacklistEntity> {

    @Insert("INSERT IGNORE INTO sys_token_blacklist (jti, expire_at) VALUES (#{jti}, #{expireAt})")
    int insertIfAbsent(@Param("jti") String jti, @Param("expireAt") java.time.LocalDateTime expireAt);

    @Select("SELECT COUNT(*) FROM sys_token_blacklist WHERE jti = #{jti}")
    int countByJti(@Param("jti") String jti);

    @Delete("DELETE FROM sys_token_blacklist WHERE expire_at < NOW()")
    int deleteExpired();
}
