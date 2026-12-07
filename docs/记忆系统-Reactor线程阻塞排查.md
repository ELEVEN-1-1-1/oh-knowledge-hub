# 记忆系统故障排查 — Reactor 线程阻塞问题

> 2026-07-16

---

## 现象

- AiSession.summary 字段始终为空
- memory.md 永远显示「（暂无）」
- 控制台出现以下 WARN 日志：
  ```
  [Memory] Rolling summary failed for session=57: 
  block()/blockFirst()/blockLast() are blocking, 
  which is not supported in thread reactor-http-nio-2
  ```

---

## 原因

### 调用链

```
ChatOrchestrator.streamChat()
  → claudeClient.sonnetStream()     ← 返回响应式 Flux，跑在 reactor-http-nio 线程
  → stream.subscribe(...)
    → onComplete 回调                ← 仍在 reactor 线程上
      → memoryTrigger.notifyTurn()   ← 调了同步方法
        → rollingSummary()
          → lightChatSync()          ← 内部调 webClient.block()
```

### 根因

`sonnetStream()` 返回的是一个 WebFlux 响应式流（`Flux<String>`），它的所有回调——包括流式结束时的 `onComplete`——都在 Netty 的 `reactor-http-nio` 线程上执行。

这个线程是**非阻塞线程**，设计原则是永不执行阻塞操作。而 `lightChatSync()` 内部用 `.block()` 等待 LLM 响应，是**阻塞操作**。Reactor 检测到阻塞操作后抛出 WARN，且不保证 `.block()` 能正常返回。

结果：滚动摘要的 LLM 调用大多数时候被跳过或中断，summary 始终为空，memory.md 永远是「（暂无）」。

---

## 定位

| 文件 | 行号 | 代码 |
|---|---|---|
| `ChatOrchestrator.java` | 232 | `stream = claudeClient.sonnetStream(...)` |
| `ChatOrchestrator.java` | 242 | `stream.subscribe(token -> ..., error -> ..., () -> { ... notifyTurn(...) })` |
| `LlmClient.java` | 325 | `sonnetStream` 实际委托给 `streamChat` |
| `LlmClient.java` | 对应位置 | `streamChat` 内部使用 `.block()` 做同步等待 |

---

## 修复

踢出 reactor 线程即可。在 `notifyTurn` 调用外包一层新线程：

```java
stream.subscribe(
    token -> { ... },
    error -> { ... },
    () -> {
        // 在独立线程执行阻塞操作，不阻塞 reactor 线程
        new Thread(() -> {
            memoryTrigger.notifyTurn(sessionId, userId);
        }).start();
        // 后续 emitter.send("[DONE]") 和 emitter.complete()
    }
);
```

或者用 `@Async` 注解：

```java
@Component
public class MemoryTrigger {
    @Async("taskExecutor")
    public void notifyTurn(Long sessionId, Long userId) { ... }
}
```

两种方式任选其一。修复后新生成的对话会正常触发滚动摘要，summary 写入，memory.md 将积累内容。已有的 session 需要手动触发一次才能补全。
