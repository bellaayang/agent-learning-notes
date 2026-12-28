# Stage 1：Build A Minimal Agent Loop（Java + Anthropic Java SDK）

## 本阶段目标

用 Java 和 Anthropic Java SDK 亲手写出一个最小的 agent loop。学完要能做到：

1. 用 LLM API 做普通对话
2. 让模型输出结构化 JSON
3. 定义工具函数（search、calculator、read_file）
4. 解析 tool call
5. 执行工具，并把结果喂回模型
6. 给 agent loop 加最大步数、超时、错误处理

学习方式：先自己理解、自己写。别人先讲思路、给提示和 review，不一上来给完整代码。

参考资料：

- Tool use 总览：https://platform.claude.com/docs/en/agents-and-tools/tool-use/overview
- Java SDK Javadoc：`javadoc.io/doc/com.anthropic/anthropic-java`

## 路线图

| 部分 | 内容 | 状态 |
|---|---|---|
| 第 1 部分 | Tool use 的概念和往返流程 | 已学 |
| 第 2 部分 | Java SDK 基础、工具定义、结构化 JSON 方案 | 已完成 |
| 第 3 部分 | 解析 `tool_use`，执行工具，回传 `tool_result` | 代码已写（Calculator），待理解确认 |
| 第 4 部分 | 把往返变成由 `stop_reason` 驱动的 agent loop | 代码已写（AgentLoop），待理解确认 |
| 第 5 部分 | 最大步数、超时、错误处理；带过 parallel tool use、`tool_choice`、strict、tool runner | 超时、步数、错误处理代码已写，其余待学 |

---

# 第 1 部分：Tool use 的概念

## 1. 核心认知：模型不执行任何东西

模型自己不会调用函数、不会读文件、不会算数。它只输出一段结构化的"意图"：**想调用哪个工具、参数是什么**。真正的执行永远由**我自己写的代码**完成。

这一点和 Stage 0 的 agent loop 对应起来看：

- "Act" 这一步，在 API 层面是模型输出一个 `tool_use` 块。
- "Observe" 这一步，是我的代码执行工具后，把结果作为 `tool_result` 放回下一次请求。
- 所以 agent 的"手脚"是我的代码，模型只是"大脑"。

## 2. 一次完整的往返流程

```
1. 我 → API：请求里带 tools（name、description、input_schema）和 messages
2. API → 我：返回 stop_reason = "tool_use"，content 里有 tool_use 块（id、name、input）
3. 我：解析 tool_use，执行对应的工具，得到结果
4. 我 → API：下一次请求里带上
     · assistant 上一轮的完整内容（含 tool_use 块）
     · 一条 user 消息，内含 tool_result 块（tool_use_id 与 tool_use 的 id 匹配）
5. API → 我：模型基于工具结果生成最终回答（stop_reason = "end_turn"）
```

## 3. 关键概念

### 3.1 API 是无状态的

服务端不记得上一次请求。**每次请求都要重发完整的历史**：用户消息、assistant 回复、tool_use、tool_result 全部带上。

推论：

- 对话越长，每次请求越大，token 成本越高（和 Stage 0 提到的"成本随轮数增长"是同一件事）。
- 历史必须由我自己维护，通常是一个 `messages` 列表，每轮往里追加。

### 3.2 `tool_use_id` 用来配对

一次回复里模型可能同时请求多个工具（parallel tool use）。每个 `tool_use` 块有唯一的 `id`，我回传的 `tool_result` 必须带上对应的 `tool_use_id`，API 才知道"这个结果是哪次调用的"。

### 3.3 `stop_reason` 决定下一步

| stop_reason | 含义 | 我该做什么 |
|---|---|---|
| `tool_use` | 模型想调用工具，还没答完 | 执行工具，回传结果，继续循环 |
| `end_turn` | 模型答完了 | 结束循环，输出最终回答 |
| `max_tokens` | 输出被 `maxTokens` 截断 | 之后学，需要专门处理 |
| 其他 | 之后学 | 之后学 |

这就是第 4 部分 agent loop 的核心判断依据：**循环是由 `stop_reason` 驱动的**。

## 4. 第 1 部分的概念自测

1. 为什么说模型"不执行"工具？谁执行？
2. 回传 `tool_result` 时，为什么必须同时带上 assistant 的 `tool_use` 内容？
3. 如果不带 `tool_use_id`，或者带错了，会出什么问题？
4. API 无状态对 agent loop 的成本有什么影响？
5. `stop_reason` 为 `end_turn` 和 `tool_use` 时，循环分别怎么走？

---

# 第 2 部分：Java SDK 基础与工具定义

## 1. 项目与依赖

- 依赖：`com.anthropic:anthropic-java`
- README 里的版本：2.59.0，要求 Java 8+（实际写之前去 Maven Central 确认是否有更新的稳定版）
- 构建工具：Maven 或 Gradle 都可以

## 2. 最小请求

流程（文档里的写法，具体方法名以 IDE 为准）：

1. `AnthropicOkHttpClient.fromEnv()` 创建客户端，它会读取环境变量 `ANTHROPIC_API_KEY`。
2. `MessageCreateParams.builder()` 构建请求，设置：
   - `maxTokens`
   - `addUserMessage(...)`
   - `model(...)`
3. `client.messages().create(params)` 发送请求，得到 `Message`。

注意：

- 从 IDE 运行时，环境变量要配在 Run Configuration 里。终端里 `export` 的变量，IDE 不一定读得到。`fromEnv()` 报错时先查这个。
- 响应的 `content` 是**块列表**，不是一段字符串。读文字要遍历块，取文字块的 `text()`。
- 后面会有 `tool_use` 块混在其中，所以遍历时要先判断块的类型。
- stop reason 在文档里只展示了 `_stopReason()`（下划线开头的是"原始值"访问器，一般返回 `JsonField`）。

## 3. 写好工具定义

### 3.1 工具定义的三部分

- `name`：工具名
- `description`：工具说明
- `input_schema`：参数的 JSON Schema

### 3.2 description 是影响效果最大的因素

官方的建议：

- **至少 3 到 4 句**。
- 要说明：
  1. 这个工具**做什么**
  2. **什么时候用**、**什么时候不用**
  3. 每个**参数的含义**
  4. **限制**（比如不能做什么、返回什么格式、有什么边界）

直觉：模型选工具、填参数，全靠读这段文字。description 写得含糊，模型就会选错工具或者填错参数。

### 3.3 schema 的写法要点

- 类型要**精确**（整数就用整数，不要一律 string）。
- 取值有限的参数，**该用 enum 就用 enum**。
- 写好 `required`。
- **每个参数都带 description**。

### 3.4 相关操作合并成一个工具

相关的操作，尽量合并成一个带 `action` 参数的工具，而不是拆成很多个工具。工具太多会增加模型选择的负担。

例子：与其拆成 `add`、`subtract`、`multiply`、`divide` 四个工具，不如一个 `calculator`，用 `operation` 参数（enum）区分。

## 4. 用 Java 类定义工具

Java SDK 支持直接用一个类来定义工具：

| 类里的内容 | 对应到工具定义 |
|---|---|
| 类名 | 转成 snake_case，作为工具名（`Calculator` → `calculator`） |
| 字段 | 作为参数 |
| `@JsonClassDescription` | 工具的 description |
| `@JsonPropertyDescription` | 参数的 description |
| `addTool(Xxx.class)` | 把它注册到请求里 |

描述用 Jackson 注解写。SDK 会根据类自动生成 `input_schema`。

## 5. 结构化 JSON 的方案

目标：让模型输出符合格式的 JSON。

Stage 1 的做法：**把工具的 `input_schema` 当作 JSON 模具**。让模型"调用"一个工具，它的 `input` 就是符合 schema 的 JSON。设置 `strict: true` 可以强制输出匹配 schema。

Structured outputs（专门的结构化输出功能）留到以后再学。

## 6. 坑点

1. **beta 与非 beta 不要混用。** SDK 文档页的工具示例用的是 beta 接口：`client.beta().messages()`，类名带 `Beta` 前缀。非 beta 的类（`MessageCreateParams` 等）不能和它们混着用。写代码时要保持同一套。
2. **以下几点文档里没有确认，以 IDE / Javadoc / 实际编译为准：**
   - `Message` 上有没有 `stopReason()` getter（返回值大概率是 `Optional`）
   - 纯文字多轮对话怎么往请求里追加 assistant 消息
   - Sonnet 的 `Model` 常量名（可在 IDE 里输入 `Model.` 看补全，或者看 `model(...)` 有没有接收 String 的重载）
   - 手写 `Tool.InputSchema` 的用法

   这些我自己查证之后，把结论补在下面的"验证记录"里。

## 7. 练习（第 2 部分作业）

### 练习 1：普通请求

建 Maven 或 Gradle 项目，发一个普通请求，打印回复文字和 stop reason（预期 `end_turn`）。

### 练习 2：`Calculator` 工具类

只写定义，先不写执行逻辑。写之前先想清楚这些设计问题：

- **数字类型**：`double` 还是 `long`？123456 × 789012 会不会有精度问题？
- **运算符**：enum 还是 String？enum 在生成的 schema 里是什么样？对模型有什么好处？
- **类 description**：3 到 4 句分别写什么？（做什么、何时用、何时不用、限制）
- **字段 description**：每个字段都要写，说明含义和取值范围。

### 练习 3：注册并观察

用 `addTool` 注册 `Calculator` 之后，分别发两个问题：

1. "123456 × 789012 等于多少？"
2. "你好"

对每个响应块，打印它的类型。如果是 `tool_use`，再打印 `id`、`name`、`input`。

预期：

- 第一个问题：`stop_reason` 是 `tool_use`，块里有 `tool_use`，`name` 是 `calculator`，`input` 里有两个数和运算符。
- 第二个问题：普通文字，`stop_reason` 是 `end_turn`，不调用工具。

这个练习的意义：**亲眼确认模型确实只"提出请求"，没有执行**，并且能自己判断什么时候该用工具、什么时候不该用。

## 8. 第 2 部分的概念自测

1. 为什么响应的 `content` 是块列表，而不是一个字符串？
2. 为什么工具的 description 比 schema 更重要？一段好的 description 应该包含哪几类信息？
3. 运算符用 enum 比用自由 String 好在哪里？
4. 为什么把相关操作合并成一个带 `action` 参数的工具通常更好？
5. 用类定义工具时，工具名、参数、描述分别从哪里来？
6. "用 `input_schema` 当 JSON 模具"是怎么让模型输出结构化 JSON 的？`strict: true` 解决了什么问题？
7. 为什么 beta 和非 beta 的类不能混用？

---

# 验证记录（边做边补）

用来记录"文档没确认、自己查证过"的结论，写清楚版本，方便以后回看。

| 问题 | 结论 | 查证方式 / SDK 版本 |
|---|---|---|
| `Message` 有没有 `stopReason()` | 有，返回 `Optional<StopReason>`；常量有 `END_TURN`、`TOOL_USE`、`MAX_TOKENS`、`STOP_SEQUENCE`、`PAUSE_TURN`、`REFUSAL` 等 | `javap` 查 3.13.0 的 jar |
| 纯文字多轮对话怎么追加 assistant 消息 | 用 `addMessage(Message)` 直接追加上一次的响应；也有 `addAssistantMessage(String)` | `javap`，3.13.0（只查了方法签名，未实际运行） |
| Sonnet 的 `Model` 常量名 | `Model.CLAUDE_SONNET_5_5`；`model(String)` 重载也存在，可直接传字符串 | `javap`，3.13.0 |
| Maven Central 最新版本 | 3.13.0（README 的 2.59.0 已经落后） | 查 `maven-metadata.xml` |
| `addTool(类.class)` 在哪套接口 | 只有 beta 版 `MessageCreateParams.Builder` 支持（`com.anthropic.models.beta.messages`，配 `client.beta().messages()`）；非 beta 版只接收 `Tool` 等对象。生成的工具默认 `strict=true`、`additionalProperties=false` | `javap` + 本地打印 schema，3.13.0（未发请求） |
| `ContentBlock` 取文字 | `isText()`、`text()`（返回 `Optional<TextBlock>`），另有 `isToolUse()` | `javap`，3.13.0 |
| 手写 `Tool.InputSchema` 的用法 | 待填 | |

---

# 后续各部分预告

## 第 3 部分：解析 `tool_use`，执行工具，回传 `tool_result`

- 在响应块里找出 `tool_use`，取出 `id`、`name`、`input`。
- 按 `name` 找到对应的 Java 方法，把 `input` 转成参数，执行。
- 把结果包成 `tool_result`（带 `tool_use_id`），连同 assistant 的 `tool_use` 内容一起加进历史，再发一次请求。
- 要实现的工具：calculator、read_file，之后再加 search。

## 第 4 部分：agent loop

- 把"请求 → 执行 → 回传"包进循环。
- 循环由 `stop_reason` 驱动：`tool_use` 继续，`end_turn` 退出。

## 第 5 部分：可靠性

- 最大步数：防止死循环（对应 Stage 0 的"循环何时停止"）。
- 超时：整个循环和单个工具都要有。
- 错误处理：工具抛异常时，不要让程序崩，而是把错误信息作为 `tool_result` 回传，让模型自己决定怎么办。
- 顺带了解：parallel tool use、`tool_choice`、strict、tool runner。
