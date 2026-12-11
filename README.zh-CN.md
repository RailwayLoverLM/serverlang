# ServerLang 服务端控制台本地化

[English](README.md)

让 Minecraft **1.20.1 (Fabric) 专用服务端**的控制台说中文——或者任何别的语言。

一条命令切换语言，原版命令反馈、参数错误提示、内置控制台消息全部按所选语言输出；没有对应翻译的内容保持原本的英文。其它模组可以通过一个小接口把自己的翻译接进来。

## 文档索引

| 文档 | 内容 | 什么时候看 |
| --- | --- | --- |
| [docs/STATUS.md](docs/STATUS.md) | 按「产物 → 传输/服务 → 消费端」拆开的每条链路状态与证据，以及只能客户端验证的实机测试清单 | 开服实测前、改完功能后确认进度时、或想知道某条链路到底做到哪一步时 |

## 它做了什么

- 接管服务端命令输出链路（`MinecraftServer#sendMessage(Text)`）。`/help`、`/tp`、`/give`、`/execute`、参数错误、命令错误全部经过这里。
- 可翻译组件按「**API 注册 → `config/serverlang/lang/*.json` → 内置语言文件**」三层查表，再退到回退语言，最后保留原文。
- 日志行格式完全不变：同一个 logger、同样的前缀，只换文本。
- 内置 `en_us`、`zh_cn`、`zh_tw`，每种 **580 条原版命令键**（`commands.*`、`command.*`、`argument.*`、`parsing.*`、`chat.type.*`），基本等于 1.20.1 原版命令反馈的全集。

## 它做不到什么

- 不翻译模组或库直接写进 `System.out`、`System.err`、SLF4J 的日志行——那些调用根本不带翻译键，也不经过命令输出链路。
- 不翻译崩溃报告、异常栈、Netty/Fabric Loader 的输出。调试信息保持原样是有意为之。
- 不改变玩家看到的内容。`environment: "server"` 表示模组只在专用服务端加载，玩家客户端仍用自己的语言设置。

## 安装

1. Minecraft 1.20.1，Fabric Loader 0.15 及以上。
2. 把 `serverlang-<版本>+mc1.20.1.jar` 和 Fabric API 丢进 `mods/`。
3. 启动服务器。首次启动即为中文（`config/serverlang.json` 里 `"language": "zh_cn"`）。

## 命令

全部需要权限等级 2（OP）。

| 命令 | 说明 |
| --- | --- |
| `/serverlang` 或 `/serverlang status` | 查看当前语言、词条数与回退语言 |
| `/serverlang list` | 列出所有可用语言 |
| `/serverlang set <语言>` | 切换控制台语言并写入配置 |
| `/serverlang reload` | 重新读取内置与外部语言文件 |
| `/serverlang missing` | 查看控制台要过、但没有任何翻译的键 |

示例：

```
> /serverlang set zh_cn
控制台语言已切换为 zh_cn（586 条）。
> /give Steve minecraft:diamond 3
已将3个钻石给予Steve
> /tp Notch 0 100 0
已将Notch传送至0.0, 100.0, 0.0
```

## 配置

首次启动生成 `config/serverlang.json`：

```json
{
  "language": "zh_cn",
  "fallbackLanguage": "en_us",
  "translateVanillaCommandFeedback": true,
  "logMissingKeys": false,
  "externalLanguageDirectory": "config/serverlang/lang"
}
```

`translateVanillaCommandFeedback: false` 完全关闭控制台改写（想和原版对照时用）。`logMissingKeys: true` 会为每个退回英文的键打一行日志。

## 添加语言

两种方式，`/serverlang reload` 都能热加载：

1. 放一个 `config/serverlang/lang/<语言码>.json`，内容就是 `{"键": "译文"}` 的普通映射。它会覆盖该语言的内置词条，也会让新语言码出现在 `/serverlang list` 里。
2. 在仓库里内置：把 `<语言码>.json` 放进 `src/main/resources/assets/serverlang/lang/`，并把语言码写进 `index.json`。

占位符沿用原版规则：`%s`、`%1$s`、`%2$s`、`%%`。某个键在当前语言缺失时先退回 `fallbackLanguage`，再退回英文原文。

## 给其它模组的接口

```java
import io.github.railwayloverlm.serverlang.api.ServerLangApi;

public void onInitialize() {
    ServerLangApi.register("mymod.command.done", "en_us", "Done: %s");
    ServerLangApi.register("mymod.command.done", "zh_cn", "完成：%s");
}
```

之后任何走到服务端控制台的 `Text.translatable("mymod.command.done", 参数)` 都会按当前语言打印，调用处一行都不用改。没注册翻译的消息保持原文，所以翻译不全也不会影响功能。

其它方法：

```java
ServerLangApi.translate("mymod.command.done", "3 个方块");  // 返回 "完成：3 个方块"，查不到返回 null
ServerLangApi.resolve(text);                                // 渲染整棵组件树
ServerLangApi.send(commandOutput, "mymod.command.done", 3);  // 已本地化后再发送
ServerLangApi.registerProvider(provider);                   // 运行时动态翻译
ServerLangApi.languages();                                  // 所有可选语言
```

自己用 logger 打印的模组，把 `LOGGER.info(...)` 换成 `ServerLangApi.send(...)` 也能纳入本地化。

## 版本支持

| Minecraft | 状态 |
| --- | --- |
| 1.20.1 | 主目标，每次 push 由 CI 构建 |
| 1.20.2 – 1.20.6 | 同一套源码预计可编译，需要用对应映射重新构建 |
| 1.21+ | 不支持，文本组件 API 已重构，需要单独分支 |

模组是服务端专用（`environment: "server"`），客户端不会加载。

## 构建

```bash
./gradlew build
# 产物：build/libs/serverlang-<版本>+mc1.20.1.jar
```

需要 JDK 17。每次 push 由 GitHub Actions 自动构建（[build.yml](.github/workflows/build.yml)）。

## 授权与致谢

代码使用 MIT 协议。内置语言文件来自 Minecraft 官方翻译，仅为让专用服务端能用非英语打印原版命令反馈而随包分发，**不**在 MIT 授权范围内。详见 [NOTICE.md](NOTICE.md)。

## 更新记录

### 未发布

- 补齐 `command.*` 这 7 个键（`command.unknown.command`、`command.context.here`、`command.unknown.argument` 等）到三个语言文件：此前 `/tp`、`/gamerule foo` 这类语法错误会在控制台打印裸 key。内置键数现为每种语言 580 条原版键。
- 做了一次专用服务端实跑（Fabric Loader 0.15.11、Minecraft 1.20.1、fabric-api 0.92.2）：命令反馈、参数错误、`list`、`gamerule`、外部语言文件、坏文件兜底和 `translateVanillaCommandFeedback` 开关都对着真实控制台输出核过。
- 新增 `docs/STATUS.md`：按链路列出状态（产物 → 传输/服务 → 消费端）与每环证据，附 P0/P1/P2 实机测试清单和空的实测记录表。
- README 增加文档索引表；此后每次功能改动除了更新记录，`docs/STATUS.md` 的状态列也要一起改。

### 0.1.0 — 首个版本

- `MinecraftServer#sendMessage(Text)` 上的控制台改写 Mixin，保留原版 logger 与日志格式。
- 三层语言存储：API 注册、外部 `config/serverlang/lang/*.json`、内置资源，再加回退语言。
- `/serverlang` 及 `status`、`list`、`set`、`reload`、`missing` 子命令。
- JSON 配置：语言、回退语言、改写开关、缺失键日志。
- 内置 `en_us`、`zh_cn`、`zh_tw`，各 573 条原版命令键（`commands.*`、`argument.*`、`parsing.*`、`chat.type.*`），外加模组自身命令消息。
- 公开接口：`ServerLangApi.register`、`registerAll`、`registerProvider`、`translate`、`resolve`、`send`、`languages`。
- GitHub Actions 构建工作流。