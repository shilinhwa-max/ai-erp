package com.aierp.common.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * 定时任务开关（V18 起：主动建议每日扫描等）。
 */
@Configuration
@EnableScheduling
public class SchedulingConfig {
}
