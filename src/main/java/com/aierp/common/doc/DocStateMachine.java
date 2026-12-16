package com.aierp.common.doc;

import com.aierp.common.exception.BizException;

import java.util.Map;
import java.util.Set;

/**
 * 单据状态机：draft → submitted → approved → posted → closed
 * 仅 draft 可改；非法迁移抛 409
 */
public final class DocStateMachine {

    public static final String DRAFT = "draft";
    public static final String SUBMITTED = "submitted";
    public static final String APPROVED = "approved";
    public static final String POSTED = "posted";
    public static final String CLOSED = "closed";

    private static final Map<String, Set<String>> TRANSITIONS = Map.of(
            DRAFT, Set.of(SUBMITTED),
            SUBMITTED, Set.of(APPROVED, DRAFT),
            APPROVED, Set.of(POSTED, CLOSED),
            POSTED, Set.of(CLOSED)
    );

    private DocStateMachine() {
    }

    public static void checkTransition(String from, String to) {
        if (from == null || to == null) {
            throw new BizException(409, "状态不允许从 [" + from + "] 迁移到 [" + to + "]");
        }
        Set<String> allowed = TRANSITIONS.getOrDefault(from, Set.of());
        if (!allowed.contains(to)) {
            throw new BizException(409, "状态不允许从 [" + from + "] 迁移到 [" + to + "]");
        }
    }

    public static void checkEditable(String status) {
        if (!DRAFT.equals(status)) {
            throw new BizException(409, "仅草稿状态可修改，当前状态 [" + status + "]");
        }
    }
}
