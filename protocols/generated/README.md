# 4.8 → 6.6 协议结构映射报告

本目录由 `tools/proto-structure-map.py` 生成。工具只读取三份 proto 与
`nameTranslation.txt`，不会改写服务端源码或 proto 源文件。

运行（使用系统中可用的 Python 3）：

```powershell
python .\tools\proto-structure-map.py
```

输出：

- `mapping-4.8-to-6.6.tsv`：全部 4.8 message/enum 的结构候选。
- `cmdid-4.8-structural.tsv`：只保留带 4.8 CmdId 的定义，便于后续核对包表。
- `proto-structure-map-summary.json`：输入路径、定义数量和匹配统计。
- `legacy-4.8-validation.tsv`：旧 4.8 deobf 与原始 4.8 obfuscated 的同版本核验。
- `legacy-4.8-validation-summary.json`：旧参考的 exact/deep/歧义/冲突统计。
- `critical-4.8-crosscheck.tsv`：登录、场景、地图、传送、背包、队伍、交互和体力相关候选。
- `Deobfuscated-4.8.generated.proto`：从原始 4.8 wire 文件重写标识符得到的独立命名空间 proto。
- `Deobfuscated-4.8.provenance.json`：逐定义记录命名来源、置信等级、未解决项和 wire 回归结果。

`status` 含义：

- `deep_unique`：六轮引用类型结构哈希后，两版均为一对一候选；这是本工具的最高置信等级。
- `shallow_unique`：字段号、基数和类型类别相同，且两版均为一对一候选；仍需人工或抓包复核。
- `ambiguous`：存在多个同结构候选，不自动选择。
- `unmatched`：没有相同结构；可能是版本增删字段或 4.8 独有协议。
- `direct_name`：两版混淆名和浅层结构都相同。本次输入中数量为 0。

注意：结构映射是候选证据，不应直接生成生产协议。尤其是空包、单字段包和常见
Req/Rsp 结构，天然会出现大量碰撞。

旧项目的 `deobf.proto` 也只作为验证证据：`exact` 必须满足同 CmdId 唯一且浅层
结构相同（无 CmdId 定义则要求同名同结构）；同 CmdId 但结构不同会明确标记为
`mismatch`，不会覆盖新项目协议。

`critical_evidence_counts` 会把旧 4.8 已有语义名与“仅由 6.6 结构推测”的候选分开。
后者不能视为已确认包名；如果某一类别的 `legacy_named` 为 0，表示旧参考没有提供
足够语义证据，而不是该功能没有协议包。

生成 namespaced proto：

```powershell
python .\tools\generate-proto48.py
```

生成器始终以 `protocols/client-4.8/Obfuscated.proto` 为 wire authority；旧 deobf 只
提供已验证名称。输出固定使用 `emu.grasscutter.net.proto48`，从而不与 6.6 生成类
混包。歧义定义使用 `Unresolved48_原混淆名`，不会猜测语义。
