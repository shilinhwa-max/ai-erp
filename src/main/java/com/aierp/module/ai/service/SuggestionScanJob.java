package com.aierp.module.ai.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 主动建议每日扫描（V18）：默认每天 08:05 执行；
 * 可通过 aierp.suggestion.cron 调整，aierp.suggestion.scheduled=false 关闭。
 */
@Component
@ConditionalOnProperty(name = "aierp.suggestion.scheduled", havingValue = "true", matchIfMissing = true)
public class SuggestionScanJob {

    private static final Logger log = LoggerFactory.getLogger(SuggestionScanJob.class);

    private final SuggestionService suggestionService;

    public SuggestionScanJob(SuggestionService suggestionService) {
        this.suggestionService = suggestionService;
    }

    @Scheduled(cron = "${aierp.suggestion.cron:0 5 8 * * *}")
    public void scanDaily() {
        try {
            suggestionService.scan();
        } catch (Exception e) {
            log.error("主动建议扫描失败", e);
        }
    }
}
