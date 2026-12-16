package com.aierp.common.idempotency;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

@Getter
@Setter
@TableName("idempotency_record")
public class IdempotencyRecordEntity {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long userId;

    private String operation;

    private String idempotencyKey;

    private String requestHash;

    /** processing / succeeded / failed */
    private String status;

    private String responseBody;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;
}
