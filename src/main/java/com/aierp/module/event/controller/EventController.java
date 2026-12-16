package com.aierp.module.event.controller;

import com.aierp.common.response.ApiResponse;
import com.aierp.module.event.entity.BizEventEntity;
import com.aierp.module.event.mapper.BizEventMapper;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "业务事件")
@RestController
@RequestMapping("/api/events")
@PreAuthorize("@authz.check('event:read')")
public class EventController {

    private final BizEventMapper eventMapper;

    public EventController(BizEventMapper eventMapper) {
        this.eventMapper = eventMapper;
    }

    /**
     * 事件流（游标拉取）：afterId 用于增量订阅
     */
    @GetMapping
    public ApiResponse<Page<BizEventEntity>> list(@RequestParam(defaultValue = "1") long page,
                                                  @RequestParam(defaultValue = "50") long size,
                                                  @RequestParam(required = false) Long afterId,
                                                  @RequestParam(required = false) String module) {
        return ApiResponse.ok(eventMapper.selectPage(new Page<>(page, size),
                new LambdaQueryWrapper<BizEventEntity>()
                        .gt(afterId != null, BizEventEntity::getId, afterId)
                        .eq(module != null, BizEventEntity::getModule, module)
                        .orderByDesc(BizEventEntity::getId)));
    }
}
