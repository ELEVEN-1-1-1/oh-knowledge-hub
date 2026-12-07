package com.oh.knowledgehub.llm;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Method;

import static org.junit.jupiter.api.Assertions.*;

/**
 * ToolRouter 安全与超时验证（Phase 2 临时验证）
 *
 * <p>runCommand / openApp 不依赖注入的 Mapper，故可直接构造 null 依赖实例。
 */
class ToolRouterSafetyTest {

    private final ObjectMapper om = new ObjectMapper();

    private Object invoke(String method, String json) throws Exception {
        ToolRouter router = new ToolRouter(null, null, null);
        Method m = ToolRouter.class.getDeclaredMethod(method, JsonNode.class);
        m.setAccessible(true);
        return m.invoke(router, om.readTree(json));
    }

    @Test
    void runCommand_timeout_terminatesLongRunning() throws Exception {
        long start = System.currentTimeMillis();
        Object result = invoke("runCommand", "{\"command\":\"ping -n 60 127.0.0.1\"}");
        long elapsed = System.currentTimeMillis() - start;
        String s = String.valueOf(result);
        System.out.println("[2.2 runCommand 超时] 结果=" + s + " 耗时=" + elapsed + "ms");
        assertTrue(s.contains("超时"), "应在 30 秒后被判定超时并终止，实际: " + s);
        assertTrue(elapsed < 45000, "不应等到 ping 自然结束（60 秒），实际耗时 " + elapsed + "ms");
    }

    @Test
    void runCommand_normal_returnsOutput() throws Exception {
        Object result = invoke("runCommand", "{\"command\":\"echo hello_phase2\"}");
        System.out.println("[2.2 runCommand 正常] 结果=" + result);
        assertTrue(String.valueOf(result).contains("hello_phase2"), "正常命令应返回输出");
    }

    @Test
    void runCommand_blockedCommand_rejected() throws Exception {
        Object result = invoke("runCommand", "{\"command\":\"shutdown /s\"}");
        System.out.println("[安全黑名单] 结果=" + result);
        assertTrue(String.valueOf(result).contains("禁止"), "黑名单命令应被拒绝");
    }

    @Test
    void openApp_nonWhitelist_rejected() throws Exception {
        Object result = invoke("openApp", "{\"app\":\"evil_app\"}");
        System.out.println("[2.3 openApp 白名单拒绝] 结果=" + result);
        assertTrue(String.valueOf(result).contains("白名单"), "非白名单应用应被拒绝");
    }
}
