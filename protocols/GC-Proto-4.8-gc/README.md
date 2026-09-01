# GC-Proto 4.8 (Grasscutter)

本目录由 `tools/build-gc-proto48.py` 可重复生成。客户端 4.8 `Obfuscated.proto` 是唯一 wire 权威；同版本旧资料与实机结果优先，4.7/5.0 是同级相邻版本命名证据，6.6 只作辅助报告。

- `deobf.proto`：完整 4.8 协议；未证明语义的定义使用 `Unresolved48_*`。
- `PacketOpcodes.java` / `PacketOpcodes48.java`：完整且去混淆的原生 4.8 CmdId 表。
- `cmdid_deobf.json` / `cmdid.csv`：便于工具读取的 CmdId。
- `cmdid_confirmed.csv`：43 个有 4.8 自身强证据的 CmdId；`cmdid_adjacent.csv`：2 个仅有 4.7/5.0 相邻证据的 CmdId。
- `cmdid_resolved.csv`：45 个已有语义候选的 CmdId；`cmdid_unresolved.csv`：2974 个仍需取证的 CmdId。
- `proto/`：4.8 confirmed 定义；`adjacent/`：相邻版本佐证定义；`unimplemented/`：等待进一步取证的定义。
- `provenance.json` / `evidence/`：每个名称的来源、置信度和结构报告。
- `verified-names.json`：本机 4.8 实机或同版本 wire 已确认的 CmdId 覆盖；优先级高于结构推导。


当前完整覆盖 4600 个 wire 定义和 3019 个客户端标注 CmdId；其中 4554 个定义仍保留稳定占位名。这里的“完整”表示 wire 结构无缺失，不冒充全部语义已经破解。

`adjacent_*` 绝不等同 confirmed；禁止用跨版本 CmdId 或仅凭猜测替换 `Unresolved48_*`。
