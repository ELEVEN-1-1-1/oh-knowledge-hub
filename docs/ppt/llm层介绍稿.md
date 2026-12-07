# llm 层介绍稿（录屏口播）

> 适用：第二幕代码讲解第 4 节 · 约 3 分钟
> 操作：在 IDEA 里展开 `com.oh.knowledgehub.llm` 包，按下列顺序逐个点开文件

---

## 开场（包展开，30 秒）

「这个包是系统的 AI 层，叫 llm。它回答一个问题：**系统怎么和大模型打交道**。整个包 6 个文件，两条主线：左边这一列是调模型（LlmClient、LlmMessages、PromptTemplates），右边这一列是让模型调用系统（ToolDefinition、ToolAgent、ToolRouter）。我按这个顺序讲。」

## 第一个：LlmMessages.java（30 秒）

「先看最小的。这是一个 DTO 文件，定义 Claude Messages API 的请求和响应结构：Request、Response、Message、流式事件 StreamEvent。为什么要有它？因为大模型接口返回的是 JSON，我们需要类型安全地把这些 JSON 映射成 Java 对象。注意这里有个 getTextContent 方法，把响应里的 content 块过滤拼接成纯文本，这是高频操作，封装成方法避免到处写重复代码。这个文件本身没什么逻辑，是数据格式的翻译层。」

## 第二个：PromptTemplates.java（30 秒）

「Prompt 模板管理。系统所有提示词都放在 resources/prompts/ 目录下的 .md 文件里，这个类在启动时把它们加载进内存缓存。get 方法支持 {{变量名}} 替换，比如把用户名填进模板。最贴心的是它内置了 fallback：如果模板文件缺失，就用写死在代码里的兜底模板，系统不至于因为缺一个文件就崩。这个设计的价值：提示词和代码分离，改提示词不用改代码，重启即生效。」

## 第三个：LlmClient.java（1 分钟，核心）

「这是全包的核心，统一 LLM 客户端。它解决了 AI 应用最常见的两个问题：

**第一，多模型切换。** 看这个 openAiFormat 布尔值：true 走 DeepSeek 的 OpenAI 兼容通道，false 走 Claude 原生 API。两个通道的请求格式完全不同，但它用同一个 webClient 变量和同一套对外方法（chatSync、streamChat）封装掉了差异。更关键的是 reconfigure 方法：运行时热重载，切换 provider、换 API key、换地址，都不需要重启，界面里改完立即生效。

**第二，模型分档。** getChatModel、getLightModel、getHeavyModel 三档：主力模型负责对话，轻量模型负责信号检测这类快任务，重模型留给深度任务。不同任务用不同档位的模型，成本就是这样省下来的。

还有一个细节值得提：流式对话分两类事件，reasoning 是思考过程，content 是最终回答。看 deepSeekStreamWithReasoning 这个方法，把 delta 里的 reasoning_content 和 content 拆成两个 StreamEvent 返回，前端就能区分展示'正在思考'和'正在输出'。这是 DeepSeek V4 的思考链能力，Claude 不支持，所以退化成普通流式。还有 vision 部分：描述图片用的独立模型、独立 API key、独立 WebClient，不会和主对话互相污染。」

## 第四个：ToolDefinition.java（15 秒）

「工具契约。一个 record，三个字段：名字、描述、参数（JSON Schema 格式）。它声明的是'模型可以调用什么'。注意这个设计：工具的描述就是给模型看的说明书，模型根据描述判断什么时候调用、传什么参数。」

## 第五个：ToolAgent.java（45 秒，亮点）

「工具调用主循环，这是系统最出彩的部分之一。流程：把工具列表发给模型 → 模型判断需要查数据 → 返回 tool_calls → 系统执行 → 结果回传 → 模型继续生成。循环最多 5 轮，防止模型陷入死循环。

两个亮点。第一，**实时可见**：每执行一个工具，就通过 SSE 往前端推一个 thought 事件，用户在界面上能看到'正在查询健康数据'、'✔ 已获取'这样的过程，而不是干等。第二，**上下文完整**：看 buildMessages 方法，工具判定用的是完整 system prompt（人格、档案、记忆都在），模型在做工具决策时不会丢失上下文。这才是它的工程价值：不是玩具 demo，是真的能把系统能力开放给模型调用。」

## 第六个：ToolRouter.java（45 秒，亮点）

「工具路由器，9 个工具的注册中心：健康数据查询、行程卡、知识库搜索、执行命令、打开应用、读文件、截屏。execute 方法一个 switch 分发到具体实现。

这里必须讲它的**安全边界**，这是 AI 应用最容易翻车的地方。看这几个常量：

- BLOCKED_CMDS：命令黑名单，shutdown、format、del、reg delete 这些危险命令直接被拒
- ALLOWED_APPS：应用白名单，只允许 calc、notepad、chrome 这些
- WORK_DIR + startsWith 检查：读文件限定在工作区目录内，路径穿越直接拒绝
- 30 秒超时：命令执行超过 30 秒强制终止

模型是自由的，但工具的边界必须用代码守住。这正好呼应系统的设计哲学：LLM 只负责语义判断，安全规则全部是确定性的代码。」

## 收尾（20 秒）

「总结这个包：左边三个文件回答'怎么调模型'，右边三个文件回答'模型能做什么'。两者合起来，系统就从一个'只会聊天的对话框'，变成了'能查数据、能执行动作的智能体'。这是 v0.3 里我认为工程含量最高的一块。」
