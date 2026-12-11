# 链路状态与实机测试清单

这份文档回答两件事：

1. **各条链路现在做到哪了**——按「产物 → 传输/服务 → 消费端」拆开，每一环标注状态与证据。
2. **哪些必须真人客户端测**——服务端能验证的（构建、命令注册、控制台输出、日志、配置文件读写）不重复列。

状态口径：

| 标记 | 含义 |
|---|---|
| ✅ 已实现 | 代码完整，且服务端已实跑验证过，或有可复现的机器证据（构建输出、脚本统计、映射核对） |
| 🟡 待实机 | 代码完整，但结论只能靠运行时确认，而该运行时还没跑过 |
| 🟠 部分 | 主体可用，但明确少了某一段 |
| ⛔ 未实现 | 只在文档/讨论里出现过 |

> 约定：每次功能改动，除了 README 的变更记录，这里的状态列也要跟着改；新增链路补一张表，测完把 🟡 改 ✅ 并在「说明 / 证据」里写清实测环境。
>
> **当前事实**：2026-12-11 做过一次专用服务端实跑（Fabric Loader 0.15.11 + Minecraft 1.20.1 + fabric-api 0.92.2，JDK 17，Linux 无头），控制台侧的环节已按实跑输出核对；**仍无任何玩家客户端联调记录**，所以玩家侧一律 🟡。

---

## 一、链路状态

### 1. 原版命令反馈链路（核心）

```
/give、/tp、/execute… ──[Brigadier 解析]──> ServerCommandSource.sendFeedback(Text)
                                              └─> MinecraftServer#sendMessage(Text)   ← Mixin 在此改写
                                                    └─> LOGGER.info(本地化文本) ──> 控制台
```

| 环节 | 状态 | 说明 / 证据 |
|---|---|---|
| Mixin 命中点存在 | ✅ 已实现 | `javap` + Yarn 1.20.1+build.10 映射核对：`MinecraftServer` 实现 `CommandOutput`，`sendMessage(Text)` 声明在本类，方法体是 `LOGGER.info(text.getString())` |
| Mixin 改写控制台输出 | ✅ 已实现 | 实跑：`give Steve stone` → `未找到玩家`（原生为 `No player was found`），启动日志无 mixin 报错 |
| 组件树渲染（可翻译内容 / 字面内容 / 兄弟节点） | ✅ 已实现 | 实跑：`gamerule foo` 输出两行——`错误的命令参数` + `gamerule foo<--[此处]`，即「可翻译 + 字面 + 可翻译」链被正确拼接与换行 |
| 占位符 `%s`、`%N$s`、`%%` | ✅ 已实现 | 实跑：`list` → `当前共有0名玩家在线（最大玩家数为2）：`（两个 `%s` 顺序填充）；静态扫描 580 条原版键只出现这三种写法 |
| 未注册翻译 → 保留原文 | 🟠 部分 | 实跑确认行为是「输出 key 本身」：修复前 `command.*` 未收录时控制台直接打印 `command.unknown.command`。回退语言里也没有该 key 时，无法还原英文原文，只能给出 key |
| 日志行格式不变 | ✅ 已实现 | 实跑：前缀仍是 `[23:06:07] [Server thread/INFO]:`，与原生行格式逐字一致，仅文本变化 |
| 命令错误（`sendError`）同样被本地化 | ✅ 已实现 | 实跑三种：`未找到玩家`、`错误的命令参数`、`应为浮点型`（`argument.float`） |
| 纯 `LOGGER.*` / `System.out` 输出 | ⛔ 未实现 | 实跑可见旁证：模组自身的启动行仍是英文（`ServerLang loaded 3 language(s)`），因为这些走 logger 不走命令链；已写进 README「它做不到什么」 |

### 2. 内置语言包链路

```
Minecraft 1.20.1 官方语言文件 ──[筛选 commands./command./argument./parsing./chat.type.]──>
    assets/serverlang/lang/{en_us,zh_cn,zh_tw}.json ──[LanguageStore.reload]──> 运行时查表
```

| 环节 | 状态 | 说明 / 证据 |
|---|---|---|
| 键集合与数量 | ✅ 已实现 | 580 条原版键（`commands.*` / `command.*` / `argument.*` / `parsing.*` / `chat.type.*`），另加模组自有 7 条：`en_us` 587、`zh_cn` 586、`zh_tw` 586 |
| `zh_cn` 覆盖率 | ✅ 已实现 | 579/580；唯一缺口 `commands.advancement.advancementNotFound` 官方中文本身没有 |
| `zh_tw` 覆盖率 | ✅ 已实现 | 579/580，缺口同上 |
| 占位符一致性 | ✅ 已实现 | 脚本比对：中英 `%s` 数量差异 0 条 |
| 语言索引 `index.json` | ✅ 已实现 | 列出 `en_us`、`zh_cn`、`zh_tw`；缺失时回落到代码内置列表 |
| 资源路径与代码常量一致 | ✅ 已实现 | `/assets/serverlang/lang/` 与 `LanguageStore.RESOURCE_ROOT` 同源；`unzip -l` 确认四个 json 全部在 jar 内 |
| 语言包被打进 jar | ✅ 已实现 | `unzip -l build/libs/serverlang-0.1.0+mc1.20.1.jar`：`assets/serverlang/lang/{index,en_us,zh_cn,zh_tw}.json` 齐全 |
| 加载后条数正确（`/serverlang status`） | ✅ 已实现 | 实跑：`控制台语言：zh_cn（已加载 586 条）。回退语言：en_us。共 3 种语言可用。` |

### 3. 外部语言文件链路

| 环节 | 状态 | 说明 / 证据 |
|---|---|---|
| 扫描 `config/serverlang/lang/*.json` | ✅ 已实现 | 实跑：放入 `xx_test.json` 后 `serverlang reload` → `loaded 4 language(s): [en_us, xx_test, zh_cn, zh_tw]` |
| 新语言出现在 `/serverlang list` 与 `set` 补全里 | ✅ 已实现 | 实跑：`可用语言：en_us, xx_test, zh_cn, zh_tw`；`set xx_test` 成功 |
| 优先级 API > 外部 > 内置 | ✅ 已实现 | 实跑：`xx_test` 只写一条 `commands.list.players`，`set xx_test` 后 `list` 输出被外部文件覆盖，其余键回退到 `en_us` 英文 |
| 文件损坏不崩服务端 | ✅ 已实现 | 实跑：塞入截断 JSON → `WARN Failed to read external language file`，服务端继续，reload 命令正常返回。**待优化**：当前会打印完整 Gson 堆栈，噪音偏大 |
| 缺失文件静默跳过 | ✅ 已实现 | 实跑：目录下只有一个自定义文件时无任何告警 |

### 4. 其他模组 API 链路

```
别的模组 ──[ServerLangApi.register(key, lang, pattern)]──> 注册表 ──[查表]──> 控制台
          └─ 或 Text.translatable(key, args) 原样发出，由 §1 的出口接手
```

| 环节 | 状态 | 说明 / 证据 |
|---|---|---|
| `register` / `registerAll` | 🟡 待实机 | 写入独立注册层，不触发 reload；缺一个真实调用方的实跑 |
| `registerProvider` 动态翻译 | 🟡 待实机 | 静态表全落空后才问 provider；缺实跑 |
| `translate` / `resolve` / `send` | 🟡 待实机 | 编译通过；缺实跑对照返回值 |
| 未注册 key 的模组消息不受影响 | 🟡 待实机 | 设计如此（保留原文）；缺实跑确认 |

### 5. 命令与配置链路

| 环节 | 状态 | 说明 / 证据 |
|---|---|---|
| `/serverlang status|list|set|reload|missing` 注册 | ✅ 已实现 | 实跑五个子命令全部响应，`help` 里能看到 `/serverlang [status|list|missing|reload|set]` |
| `set` 写回 `config/serverlang.json` | ✅ 已实现 | 实跑：`set en_us` 后文件内 `"language": "en_us"` 已落盘 |
| 权限等级 2 | 🟡 待实机 | 代码要求 level 2；控制台是 level 4，服务端侧无法构造「不足权限」的对照，需玩家账号验证 |
| 配置默认值与缺字段补齐 | 🟡 待实机 | 首次启动确实生成了 `config/serverlang.json`，但「删字段后自动补默认」未单独验 |
| `translateVanillaCommandFeedback=false` 完全关闭改写 | ✅ 已实现 | 实跑：开关置 false 重启后，`give Steve stone` / `gamerule foo` / `list` 全部回到原版英文 |
| `missing` 统计 | ✅ 已实现 | 实跑：补齐 `command.*` 后输出 `自启动以来没有记录到缺失的翻译键。`；此前能准确列出 3 个缺键 |

### 6. 构建与发布链路

| 环节 | 状态 | 说明 / 证据 |
|---|---|---|
| Gradle 8.7 + Loom 1.6 + Yarn 1.20.1+build.10 组合可用 | ✅ 已实现 | 本地 `./gradlew build` 成功（3m42s，`Fabric Loom: 1.6.12`），产出 `serverlang-0.1.0+mc1.20.1.jar` |
| `withSourcesJar()` 让本地构建卡在 `:remapping sources` | 🟠 部分 | 去掉 `withSourcesJar()` 后构建立即成功；带着它本地会停在 `SourceRemapper.createMercuryWithClassPath`（CI 上不受影响）。是否保留 sources jar 待定 |
| CI 构建（`./gradlew build` + 上传产物） | ✅ 已实现 | GitHub Actions `build` 工作流在 main 上 passing |
| 产物命名 | ✅ 已实现 | 实际产物 `build/libs/serverlang-0.1.0+mc1.20.1.jar` |
| 版本约束（`>=1.20 <1.20.2`） | ✅ 已实现 | `fabric.mod.json` 静态声明 |
| 1.20.2 – 1.20.6 兼容 | ⛔ 未实现 | 未换映射构建、未实跑；README 只写「预计可编译」 |
| 1.21+ | ⛔ 未实现 | 文本组件 API 已重构，需要单独分支 |

### 7. 玩家侧隔离链路

```
玩家客户端 ──[自己执行命令/收广播]──> 客户端语言渲染（不受本模组影响）
```

| 环节 | 状态 | 说明 / 证据 |
|---|---|---|
| `environment: "server"`，客户端不加载 | 🟡 待实机 | `fabric.mod.json` 已声明；缺客户端实机：装进客户端 `mods/` 应被跳过 |
| 玩家自己的命令反馈不被改写 | 🟡 待实机 | 只拦 `MinecraftServer#sendMessage`，玩家走 `ServerPlayerEntity.sendMessage`；缺客户端实机确认 |
| OP 不会收到 `/serverlang` 的广播回显 | 🟡 待实机 | 回显统一 `sendFeedback(..., false)`；缺客户端实机确认 |
| `/serverlang` 的 Tab 补全 | 🟡 待实机 | 语言列表由 `CommandSource.suggestMatching` 提供；缺客户端实机 |

---

## 二、实机测试清单

> 只列**客户端才能验证**的项。服务端能验的（启动日志、控制台输出、命令返回值、配置文件读写、jar 内容）不在这里重复，已在上面的状态表里给了实跑证据。
> 目前这些项一条都没测过。

### P0 不测就可能坏 / 影响核心体验

- [ ] 玩家执行 `/give`、`/tp` 后，自己聊天栏仍是客户端语言，没有被服务端中文顶掉
- [ ] 服务端切到 `zh_cn` 时，在线玩家界面无异常：不出现未翻译 key、不出现乱码方块
- [ ] 中文客户端 + 英文服务端（`language=en_us`）同时成立时，玩家侧仍全中文
- [ ] 多名玩家在线时切换控制台语言，任何玩家界面都不受影响、不重连

### P1 边界与回归

- [ ] OP 玩家能看到 `/serverlang` 的 Tab 补全，且补全列表与 `/serverlang list` 一致
- [ ] OP 玩家执行 `/serverlang set zh_cn` 时，自己聊天栏**不**出现该命令的回显（`broadcastToOps=false` 的预期表现）
- [ ] 非 OP 玩家执行 `/serverlang` → 客户端提示无权限（对应状态表里「权限等级 2」那条）
- [ ] 把本模组丢进客户端 `mods/` 启动，加载器跳过它、无报错（`environment: "server"` 的预期表现）
- [ ] 玩家发出含中文的命令参数（如 `/say 你好`）时，控制台与玩家侧都正常显示，不乱码

### P2 顺手看

- [ ] 装了 ModMenu 的客户端不列出 ServerLang
- [ ] 玩家断线重连后界面正常，无残留提示
- [ ] 服务端把语言来回切几次（`zh_cn` ↔ `en_us`），客户端表现始终一致

---

## 三、实测记录（测完往这里填）

| 日期 | 环境（服务端版本 / 客户端版本 / 语言对） | 结果 | 备注 |
|---|---|---|---|
| 2026-12-11 | Fabric Loader 0.15.11 + MC 1.20.1 + fabric-api 0.92.2，JDK 17，Linux 无头；无客户端 | 控制台侧全项通过，发现 3 个问题（1 个已修） | 见下方「本轮实跑发现」；全程无玩家连接 |

### 本轮实跑发现（2026-12-11）

1. **已修**：`command.*` 这 7 个键没进内置语言包，导致 `/tp`、`/gamerule foo` 这类语法错误在控制台打印裸 key（`command.unknown.command`、`command.context.here`）。已按官方 1.20.1 语言文件补齐 `en_us` / `zh_cn` / `zh_tw`，复测输出为 `未知或不完整的命令，错误见下` + `tp<--[此处]`，`serverlang missing` 归零。
2. **待定**：回退语言也查不到 key 时，控制台会打印 key 本身而不是英文原文（内置词典只收了命令相关的键）。要不要在缺失时改印一个显式标记（如 `<missing: key>`）需要决定。
3. **待优化**：外部语言文件是坏 JSON 时会输出完整 Gson 堆栈，功能不崩但噪音大，可以只留一行 warn。