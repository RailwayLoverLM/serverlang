# 链路状态与实机测试清单

这份文档回答两件事：

1. **各条链路现在做到哪了**——按「产物 → 传输/服务 → 消费端」拆开，每一环标注状态与证据。
2. **哪些必须真人客户端测**——服务端能验证的（构建、命令注册、控制台输出、日志、配置文件读写）不重复列。

状态口径：

| 标记 | 含义 |
|---|---|
| ✅ 已实现 | 代码完整，且有可复现的机器证据（构建输出、脚本统计、映射/字节码核对），或服务端已实跑 |
| 🟡 待实机 | 代码完整，但结论只能靠运行时（控制台或客户端）确认 |
| 🟠 部分 | 主体可用，但明确少了某一段 |
| ⛔ 未实现 | 只在文档/讨论里出现过 |

> 约定：每次功能改动，除了 README 的变更记录，这里的状态列也要跟着改；新增链路补一张表，测完把 🟡 改 ✅ 并在「说明 / 证据」里写清实测环境。
>
> **当前事实**：本仓库到目前为止**没有做过一次专用服务端实跑**，也没有任何玩家客户端联调记录；唯一跑过的机器证据是 GitHub Actions 的构建。因此凡是需要运行时才能确认的环节一律标 🟡，「说明」里写清缺的是「服务端实跑」还是「客户端实机」。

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
| Mixin 改写控制台输出 | 🟡 待实机 | 代码已接线，编译通过；**缺一次服务端实跑**：启动后执行 `/give` 看控制台是否为中文 |
| 组件树渲染（可翻译内容 / 字面内容 / 兄弟节点） | 🟡 待实机 | 递归逻辑完整；缺实跑对照（含 `Text.literal().append(translatable)` 这类混合结构） |
| 占位符 `%s`、`%N$s`、`%%` | ✅ 已实现 | 脚本扫过 1.20.1 全部 573 条命令键，只出现这三种；格式化自实现，不走 `String.format` |
| 未注册翻译 → 保留原文 | 🟡 待实机 | 路径存在（查表三层全落空 → 用原 key/fallback）；缺实跑：故意留一个未翻译 key 看输出 |
| 日志行格式不变 | 🟡 待实机 | 通过 `@Shadow` 复用原版 `MinecraftServer.LOGGER`，不新建 logger；前缀是否与原生完全一致要实跑比对 |
| 命令错误（`sendError`）同样被本地化 | 🟡 待实机 | 依赖 `ServerCommandSource.sendError → CommandOutput.sendMessage` 这条既有链路；缺实跑（故意触发参数错误） |
| 纯 `LOGGER.*` / `System.out` 输出 | ⛔ 未实现 | 不经过命令输出链路，不做无侵入翻译；已写进 README「它做不到什么」 |

### 2. 内置语言包链路

```
Minecraft 1.20.1 官方语言文件 ──[筛选 commands./argument./parsing./chat.type.]──>
    assets/serverlang/lang/{en_us,zh_cn,zh_tw}.json ──[LanguageStore.reload]──> 运行时查表
```

| 环节 | 状态 | 说明 / 证据 |
|---|---|---|
| 键集合与数量 | ✅ 已实现 | 取自 1.20.1 `client.jar` 内 `en_us.json`（573 键，含模组自有 7 条共 580） |
| `zh_cn` 覆盖率 | ✅ 已实现 | 572/573；唯一缺口 `commands.advancement.advancementNotFound` 官方中文本身没有 |
| `zh_tw` 覆盖率 | ✅ 已实现 | 572/573，缺口同上 |
| 占位符一致性 | ✅ 已实现 | 脚本比对：中英 `%s` 数量差异 0 条 |
| 语言索引 `index.json` | ✅ 已实现 | 列出 `en_us`、`zh_cn`、`zh_tw`；缺失时回落到代码内置列表 |
| 资源路径与代码常量一致 | ✅ 已实现 | `/assets/serverlang/lang/` 与 `LanguageStore.RESOURCE_ROOT` 同源 |
| 语言包被打进 jar | 🟡 待实机 | `processResources` 走默认打包；**缺一次产物解包确认**（`unzip -l` 看 lang 目录） |
| 加载后条数正确（`/serverlang status`） | 🟡 待实机 | 预期 zh_cn 579 条；缺服务端实跑 |

### 3. 外部语言文件链路

| 环节 | 状态 | 说明 / 证据 |
|---|---|---|
| 扫描 `config/serverlang/lang/*.json` | 🟡 待实机 | 目录不存在时静默跳过；缺实跑：放一个文件后 `/serverlang reload` |
| 新语言出现在 `/serverlang list` 与 `set` 补全里 | 🟡 待实机 | 依赖 reload 后重算 `languages`；缺实跑 |
| 优先级 API > 外部 > 内置 | 🟡 待实机 | 实现顺序固定在 `LanguageStore#lookup`；缺实跑对照（同名 key 三层各写一次） |
| 文件损坏不崩服务端 | 🟡 待实机 | `try/catch` + `warn` 日志；缺实跑：塞一段坏 JSON |

### 4. 其他模组 API 链路

```
别的模组 ──[ServerLangApi.register(key, lang, pattern)]──> 注册表 ──[查表]──> 控制台
          └─ 或 Text.translatable(key, args) 原样发出，由 §1 的出口接手
```

| 环节 | 状态 | 说明 / 证据 |
|---|---|---|
| `register` / `registerAll` | 🟡 待实机 | 写入独立注册层，不触发 reload；缺实跑（写测试模组或临时命令注入） |
| `registerProvider` 动态翻译 | 🟡 待实机 | 静态表全落空后才问 provider；缺实跑 |
| `translate` / `resolve` / `send` | 🟡 待实机 | 编译通过；缺实跑对照返回值 |
| 未注册 key 的模组消息不受影响 | 🟡 待实机 | 设计如此（保留原文），缺实跑确认不产生歧义输出 |

### 5. 命令与配置链路

| 环节 | 状态 | 说明 / 证据 |
|---|---|---|
| `/serverlang status|list|set|reload|missing` 注册 | 🟡 待实机 | 走 Fabric `CommandRegistrationCallback`；编译通过，缺服务端实跑 |
| `set` 写回 `config/serverlang.json` | 🟡 待实机 | 立即 `save()`；缺实跑：改完重启看是否保留 |
| 权限等级 2 | 🟡 待实机 | `requires(source -> source.hasPermissionLevel(2))`；缺实跑：非 OP 执行应被拒 |
| 配置默认值与缺字段补齐 | 🟡 待实机 | 首次启动生成文件、旧文件缺字段补默认；缺实跑 |
| `translateVanillaCommandFeedback=false` 完全关闭改写 | 🟡 待实机 | 开关在 Mixin 入口判断；缺实跑对照（关掉后应为原版英文） |
| `missing` 统计 | 🟡 待实机 | 运行时记录未命中 key；缺实跑 |

### 6. 构建与发布链路

| 环节 | 状态 | 说明 / 证据 |
|---|---|---|
| Gradle 8.7 + Loom 1.6 + Yarn 1.20.1+build.10 组合可用 | ✅ 已实现 | CI 日志出现 `Fabric Loom: 1.6.12`，构建通过 |
| CI 构建（`./gradlew build` + 上传产物） | ✅ 已实现 | GitHub Actions `build` 工作流在 main 上 passing |
| 源码编译通过 | ✅ 已实现 | CI `:compileJava` 通过；另用命名映射 MC 包 + Fabric API + Mixin 做过一次独立 `javac`（10 个类） |
| 产物命名 | ✅ 已实现 | `build.gradle` 推导：`serverlang-0.1.0+mc1.20.1.jar` |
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
| OP 不会收到 `/serverlang` 的广播回显 | 🟡 待实机 | 所有回显用 `sendFeedback(..., false)`；缺客户端实机确认 |
| `/serverlang` 的 Tab 补全 | 🟡 待实机 | 语言列表由 `CommandSource.suggestMatching` 提供；缺客户端实机 |

---

## 二、实机测试清单

> 只列**客户端才能验证**的项。服务端能验的（启动日志、控制台输出、命令返回值、配置文件读写、jar 内容）不在这里重复。
> 目前这些项一条都没测过。

### P0 不测就可能坏 / 影响核心体验

- [ ] 玩家执行 `/give`、`/tp` 后，自己聊天栏仍是客户端语言，没有被服务端中文顶掉
- [ ] 服务端切到 `zh_cn` 时，在线玩家界面无异常：不出现未翻译 key、不出现乱码方块
- [ ] 中文客户端 + 英文服务端（`language=en_us`）同时成立时，玩家侧仍全中文
- [ ] 多名玩家在线时切换控制台语言，任何玩家界面都不受影响、不重连

### P1 边界与回归

- [ ] OP 玩家能看到 `/serverlang` 的 Tab 补全，且补全列表与 `/serverlang list` 一致
- [ ] OP 玩家执行 `/serverlang set zh_cn` 时，自己聊天栏**不**出现该命令的回显（`broadcastToOps=false` 的预期表现）
- [ ] 非 OP 玩家执行 `/serverlang` → 客户端提示无权限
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
| | | | |