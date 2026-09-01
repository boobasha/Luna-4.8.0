# Luna-4.8.0

> **Work in progress:** this repository tracks an unfinished native OSRELWin 4.8.0
> protocol port. Core gameplay works, while some shop, wish, profile, and world
> interactions are still being verified against the 4.8 client.

Luna-4.8.0 面向 OSRELWin 4.8.0 客户端，正在将服务端与客户端补丁迁移到原生 4.8 协议。
服务端最初从 LunaGC 6.6.0 分支移植，后续实现以 4.8 客户端协议和实机行为为准。
## 目录

- `server/LunaGC-6.6.0`：LunaGC 6.6.0 服务端源码与构建产物。
- `protocols/client-4.8/Obfuscated.proto`：4.8 客户端混淆协议。
- `protocols/genshin-protocol-master/6.6.0`：6.6.0 原始/反混淆协议与名称映射。
- `resources/source-4.8`：OSRELWin 4.8.0 资源原件，只读来源。
- `resources/source-6.6`：LunaGC 6.6.0 Resources 原件，只读来源。
- `resources/merged-4.8-with-gs-lua`：当前正式运行资源，包含已筛选的 4.8 Scene 与 Quest/Share Lua 覆盖层。
- `resources/merged-4.8-server-first`：不含 GS_Lua 覆盖层的已验证基线，可用于回归对照。
- `resources/merged-4.8`：早期 OSREL-first 失败候选，仅保留用于差异核对，不用于启动。
- `client_patch/hk4e-patch-4.8`：从旧项目提取的客户端补丁源码，后续在这里重构。
- `tools/injector`：客户端注入与调试工具。
- `tools`：资源合并、协议生成和启动脚本。
- `docs`：构建状态、资源差异和移植记录。
- `archives`：原始压缩包与旧补丁源码快照，不参与运行。

## 资源合并原则

1. LunaGC 6.6 Resources 是服务端可解析的公共文件基线。
2. OSRELWin 4.8.0 资源补充基线中不存在的 4.8 版本路径。
3. 这样可以保留 4.8 独有场景和数据，同时避免 OSREL 导出中仍混淆或错位的公共字段名。
4. 两套原件目录始终只读；合并与验证只在独立运行目录进行。

## 当前状态

- LunaGC 6.6.0 未修改基线已成功编译。
- 正式资源已完整解析 107 个资源段、222,392 个对象，并生成与 GS_Lua 覆盖层一致的资源缓存。
- 4.8/6.6 协议结构映射报告和服务端协议边界设计已经生成。
- 客户端补丁已完成审计，正在重构最小生产功能、可配置地址与可选诊断网页。
