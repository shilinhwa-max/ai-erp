package com.aierp.module.ai;

import com.aierp.common.exception.BizException;
import com.aierp.module.ai.entity.AiBotEntity;
import com.aierp.module.ai.service.AiBotService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.jdbc.Sql;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@Sql(scripts = "/sql/clean-bot.sql", executionPhase = Sql.ExecutionPhase.BEFORE_TEST_METHOD)
class AiBotServiceTest {

    @Autowired
    AiBotService service;

    @Test
    void crud() {
        AiBotEntity e = new AiBotEntity();
        e.setCode("TEST_BOT");
        e.setName("测试机器人");
        e.setDescription("用于测试");
        e.setScheduleCron("0 0 9 * * ?");
        e.setEnabled(1);
        e.setConfigJson("{}");

        var created = service.create(e);
        assertNotNull(created.getId());

        var got = service.get(created.getId());
        assertEquals("测试机器人", got.getName());

        got.setName("更新名称");
        service.update(created.getId(), got);
        assertEquals("更新名称", service.get(created.getId()).getName());

        service.delete(created.getId());
        assertNull(service.get(created.getId()));
    }

    @Test
    void executeSuccess() {
        AiBotEntity e = new AiBotEntity();
        e.setCode("suggestion_scan");
        e.setName("建议扫描");
        e.setEnabled(1);
        var created = service.create(e);

        var exec = service.execute(created.getId());
        assertEquals("success", exec.getStatus());
        assertNotNull(exec.getResult());
    }

    @Test
    void executeDisabledRejected() {
        AiBotEntity e = new AiBotEntity();
        e.setCode("disabled_bot");
        e.setName("已停用");
        e.setEnabled(0);
        var created = service.create(e);
        assertThrows(BizException.class, () -> service.execute(created.getId()));
    }

    @Test
    void duplicateCodeRejected() {
        AiBotEntity e = new AiBotEntity();
        e.setCode("DUP_BOT");
        e.setName("A");
        e.setEnabled(1);
        service.create(e);
        assertThrows(BizException.class, () -> service.create(e));
    }
}
