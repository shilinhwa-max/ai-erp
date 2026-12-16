package com.aierp.common.doc;

import com.aierp.common.exception.BizException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 单据状态机（R-07 / 流程文件 §4 步骤 1.2）
 */
class DocStateMachineTest {

    @ParameterizedTest(name = "合法迁移 {0} -> {1}")
    @CsvSource({
            "draft,     submitted",
            "submitted, approved",
            "submitted, draft",
            "approved,  posted",
            "approved,  closed",
            "posted,    closed"
    })
    @DisplayName("合法迁移不应抛异常")
    void legalTransitionsPass(String from, String to) {
        assertDoesNotThrow(() -> DocStateMachine.checkTransition(from, to));
    }

    @ParameterizedTest(name = "非法迁移 {0} -> {1}")
    @CsvSource({
            "draft,     approved",
            "draft,     posted",
            "draft,     closed",
            "submitted, posted",
            "submitted, closed",
            "approved,  submitted",
            "approved,  draft",
            "posted,    draft",
            "posted,    approved",
            "closed,    draft",
            "closed,    posted"
    })
    @DisplayName("非法迁移必须抛 409")
    void illegalTransitionsRejected(String from, String to) {
        BizException e = assertThrows(BizException.class,
                () -> DocStateMachine.checkTransition(from, to));
        assertEquals(409, e.getCode());
        assertTrue(e.getMessage().contains(from) && e.getMessage().contains(to));
    }

    @Test
    @DisplayName("跳过审批直接过账（AI 最常见的越权尝试）必须被拒绝")
    void cannotSkipApproval() {
        assertThrows(BizException.class,
                () -> DocStateMachine.checkTransition(DocStateMachine.DRAFT, DocStateMachine.POSTED));
    }

    @Test
    @DisplayName("重复过账（posted -> posted）必须被拒绝")
    void cannotDoublePost() {
        assertThrows(BizException.class,
                () -> DocStateMachine.checkTransition(DocStateMachine.POSTED, DocStateMachine.POSTED));
    }

    @Test
    @DisplayName("未知状态一律拒绝")
    void unknownStateRejected() {
        assertThrows(BizException.class, () -> DocStateMachine.checkTransition("unknown", "draft"));
        assertThrows(BizException.class, () -> DocStateMachine.checkTransition(null, "draft"));
    }

    @Test
    @DisplayName("仅 draft 可编辑")
    void onlyDraftEditable() {
        assertDoesNotThrow(() -> DocStateMachine.checkEditable(DocStateMachine.DRAFT));
        for (String s : new String[]{DocStateMachine.SUBMITTED, DocStateMachine.APPROVED,
                DocStateMachine.POSTED, DocStateMachine.CLOSED}) {
            BizException e = assertThrows(BizException.class, () -> DocStateMachine.checkEditable(s));
            assertEquals(409, e.getCode());
        }
    }
}