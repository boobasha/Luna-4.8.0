#!/usr/bin/env python3
"""Build the maintainable GC-Proto-4.8-gc tree from the client 4.8 wire dump.

The client dump is the only wire authority. Names are accepted only from a
structurally validated same-version source. Adjacent 4.7/5.0 agreement may
provide a proposed semantic name, but is always labelled adjacent evidence and
never counted as confirmed. Everything else gets a stable placeholder.
"""

from __future__ import annotations

import argparse
import csv
import hashlib
import importlib.util
import json
import re
import shutil
import sys
from pathlib import Path
from types import SimpleNamespace


OBF_RE = re.compile(r"[A-Z]{6,}")
IDENT_RE = re.compile(r"\b[A-Za-z_]\w*\b")
FIELD_RE = re.compile(r"^\s*(?:(?:optional|required|repeated)\s+)?(?:map\s*<[^>]+>|[.]?[A-Za-z_]\w*(?:[.][A-Za-z_]\w*)*)\s+([A-Za-z_]\w*)\s*=\s*(\d+)\b")
ENUM_RE = re.compile(r"^\s*([A-Za-z_]\w*)\s*=\s*(-?\d+)\b")
ONEOF_RE = re.compile(r"^\s*oneof\s+([A-Za-z_]\w*)\s*\{")
PRIMITIVES = {
    "double", "float", "int32", "int64", "uint32", "uint64", "sint32",
    "sint64", "fixed32", "fixed64", "sfixed32", "sfixed64", "bool",
    "string", "bytes",
}
CONFIRMED_CONFIDENCE = {
    "confirmed_live", "confirmed_same_version", "same_version_exact",
    "same_version_deep_unique",
}


def load_module(name: str, path: Path):
    spec = importlib.util.spec_from_file_location(name, path)
    if spec is None or spec.loader is None:
        raise RuntimeError(f"Cannot load {path}")
    module = importlib.util.module_from_spec(spec)
    sys.modules[name] = module
    spec.loader.exec_module(module)
    return module


def semantic(name: str) -> bool:
    return bool(name) and not bool(OBF_RE.fullmatch(name)) and not name.startswith("Unresolved48_")


def read_rows(path: Path) -> dict[str, dict[str, str]]:
    with path.open("r", encoding="utf-8-sig", newline="") as handle:
        return {row["name_4_8"]: row for row in csv.DictReader(handle, delimiter="\t")}


def fields_from_body(body: str) -> dict[int, str]:
    result: dict[int, str] = {}
    for line in body.splitlines():
        match = FIELD_RE.match(line)
        if match:
            result[int(match.group(2))] = match.group(1)
    return result


def oneofs_from_body(body: str) -> list[str]:
    return [match.group(1) for line in body.splitlines() if (match := ONEOF_RE.match(line))]


def enum_values_from_body(body: str) -> list[tuple[str, int]]:
    return [(match.group(1), int(match.group(2))) for line in body.splitlines() if (match := ENUM_RE.match(line))]


def safe_enum_name(type_name: str, value: int, index: int) -> str:
    base = re.sub(r"(?<!^)(?=[A-Z])", "_", type_name).upper()
    number = f"NEG_{abs(value)}" if value < 0 else str(value)
    return f"{base}_VALUE_{number}_{index}"


def make_proto3_enum_compilable(block_text: str) -> str:
    """Move an existing zero-valued member to the front without changing wire values."""
    lines = block_text.splitlines(keepends=True)
    values = [(index, int(match.group(2))) for index, line in enumerate(lines)
              if (match := ENUM_RE.match(line))]
    if not values or values[0][1] == 0:
        return block_text
    zero = next((item for item in values if item[1] == 0), None)
    if zero is None:
        raise RuntimeError("Proto3 enum has no zero-valued member")
    zero_index, _zero_value = zero
    first_index, _first_value = values[0]
    zero_line = lines.pop(zero_index)
    lines.insert(first_index, zero_line)
    return "".join(lines)


def java_identifier(name: str) -> str:
    value = re.sub(r"[^A-Za-z0-9_]", "_", name)
    if not value or value[0].isdigit():
        value = "_" + value
    return value


def main() -> None:
    root = Path(__file__).resolve().parents[1]
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--output", type=Path, default=root / "protocols/GC-Proto-4.8-gc")
    args = parser.parse_args()

    mapper = load_module("proto_structure_map_gc48", Path(__file__).with_name("proto-structure-map.py"))
    generator = load_module("generate_proto48_gc48", Path(__file__).with_name("generate-proto48.py"))

    raw_path = root / "protocols/client-4.8/Obfuscated.proto"
    verified_names_path = root / "protocols/client-4.8/verified-names.json"
    legacy_path = root / "protocols/reference-inputs/legacy-4.8/deobf.proto"
    ref47 = root / "protocols/reference-inputs/gc-proto-4.7"
    ref50 = root / "protocols/reference-inputs/gc-proto-5.0"
    ref66 = root / "protocols/genshin-protocol-master/6.6.0"
    output = args.output
    evidence = output / "evidence"
    output.mkdir(parents=True, exist_ok=True)
    evidence.mkdir(parents=True, exist_ok=True)

    references = {
        "4.7": (ref47 / "obfuscated.proto", ref47 / "deobf.proto", ref47 / "nameTranslation.txt"),
        "5.0": (ref50 / "obfuscated.proto", ref50 / "deobf.proto", ref50 / "nameTranslation.txt"),
        "6.6": (ref66 / "Obfuscated.proto", ref66 / "Deobfuscated.proto", ref66 / "nameTranslation.txt"),
    }
    mapping_rows: dict[str, dict[str, dict[str, str]]] = {}
    reference_texts: dict[str, str] = {}
    reference_blocks: dict[str, dict[str, object]] = {}
    for version, (obf, deobf, translations) in references.items():
        report_dir = evidence / version
        ns = SimpleNamespace(
            proto48=raw_path, obf66=obf, deobf66=deobf,
            translations=translations, output=report_dir, legacy48=legacy_path,
        )
        mapper.build_reports(ns)
        mapping_rows[version] = read_rows(report_dir / "mapping-4.8-to-6.6.tsv")
        reference_texts[version] = deobf.read_text(encoding="utf-8-sig")
        _blocks, reference_blocks[version] = generator.source_blocks(reference_texts[version], mapper)

    raw_text = raw_path.read_text(encoding="utf-8-sig")
    legacy_text = legacy_path.read_text(encoding="utf-8-sig")
    raw_defs = mapper.parse_proto(raw_path)
    legacy_defs = mapper.parse_proto(legacy_path)
    aligned = generator.align_definitions(raw_defs, legacy_defs, mapper)
    raw_blocks, raw_by_name = generator.source_blocks(raw_text, mapper)
    _legacy_blocks, legacy_by_name = generator.source_blocks(legacy_text, mapper)

    chosen: dict[str, dict[str, object]] = {}
    for original in raw_defs:
        legacy_name = str(aligned[original]["selected"])
        if legacy_name and semantic(legacy_name):
            alignment_status = str(aligned[original]["status"])
            chosen[original] = {
                "name": legacy_name, "source": f"same_version_{alignment_status}",
                "confidence": f"same_version_{alignment_status}", "reference": "legacy",
                "reference_name": legacy_name,
            }
            continue

        deep: list[tuple[str, str, str]] = []
        shallow: list[tuple[str, str, str]] = []
        for version in references:
            row = mapping_rows[version][original]
            name = row["name_6_6_semantic"]
            if not semantic(name):
                continue
            item = (version, name, name)
            if row["status"] == "deep_unique":
                deep.append(item)
            elif row["status"] == "shallow_unique":
                shallow.append(item)

        primary_deep = [item for item in deep if item[0] in {"4.7", "5.0"}]
        primary_deep_names = {item[1] for item in primary_deep}
        if {item[0] for item in primary_deep} == {"4.7", "5.0"} and len(primary_deep_names) == 1:
            version, name, reference_name = primary_deep[0]
            chosen[original] = {
                "name": name, "source": "4.7_5.0_adjacent_deep_evidence",
                "confidence": "adjacent_high", "reference": version,
                "reference_name": reference_name,
            }
        else:
            primary_shallow = [item for item in shallow if item[0] in {"4.7", "5.0"}]
            primary_shallow_names = {item[1] for item in primary_shallow}
            if len(primary_shallow) == 2 and len(primary_shallow_names) == 1:
                version, name, reference_name = primary_shallow[0]
                chosen[original] = {
                    "name": name, "source": "4.7_5.0_adjacent_shallow_agreement",
                    "confidence": "adjacent_medium", "reference": version,
                    "reference_name": reference_name,
                }
            else:
                chosen[original] = {
                    "name": f"Unresolved48_{original}", "source": "stable_placeholder",
                    "confidence": "unresolved", "reference": "legacy",
                    "reference_name": legacy_name,
                }

    cmdid_to_original = {
        int(definition.cmdid): original
        for original, definition in raw_defs.items()
        if definition.cmdid is not None
    }
    verified_document = json.loads(verified_names_path.read_text(encoding="utf-8"))
    verified_commands = verified_document.get("commands", [])
    adjacent_commands = verified_document.get("adjacent_commands", [])
    unbound_commands = verified_document.get("unbound_commands", [])
    seen_verified_ids: set[int] = set()
    seen_verified_names: set[str] = set()
    for command in verified_commands:
        cmdid = int(command["id"])
        name = str(command["name"])
        evidence_name = str(command["evidence"])
        if cmdid in seen_verified_ids:
            raise RuntimeError(f"Duplicate verified CmdId: {cmdid}")
        if name in seen_verified_names:
            raise RuntimeError(f"Duplicate verified semantic name: {name}")
        if cmdid not in cmdid_to_original:
            raise RuntimeError(f"Verified CmdId is absent from native 4.8 proto: {cmdid} ({name})")
        if not semantic(name):
            raise RuntimeError(f"Invalid verified semantic name: {name}")
        seen_verified_ids.add(cmdid)
        seen_verified_names.add(name)
        original = cmdid_to_original[cmdid]
        chosen[original] = {
            "name": name,
            "source": evidence_name,
            "confidence": "confirmed_live" if evidence_name.startswith("live_verified") else "confirmed_same_version",
            "reference": "legacy",
            "reference_name": str(aligned[original]["selected"]),
        }
    for command in unbound_commands:
        cmdid = int(command["id"])
        name = str(command["name"])
        if cmdid in cmdid_to_original:
            raise RuntimeError(f"Unbound CmdId unexpectedly became bindable: {cmdid} ({name})")
        if not semantic(name):
            raise RuntimeError(f"Invalid unbound semantic name: {name}")
    for command in adjacent_commands:
        cmdid = int(command["id"])
        name = str(command["name"])
        if cmdid not in cmdid_to_original:
            raise RuntimeError(f"Adjacent CmdId is absent from native 4.8 proto: {cmdid} ({name})")
        if not semantic(name):
            raise RuntimeError(f"Invalid adjacent semantic name: {name}")
        original = cmdid_to_original[cmdid]
        if chosen[original]["confidence"] not in CONFIRMED_CONFIDENCE:
            chosen[original] = {
                "name": name,
                "source": str(command["evidence"]),
                "confidence": "adjacent_evidence",
                "reference": "legacy",
                "reference_name": str(aligned[original]["selected"]),
            }

    by_name: dict[str, list[str]] = {}
    for original, item in chosen.items():
        by_name.setdefault(str(item["name"]), []).append(original)
    for name, originals in by_name.items():
        if len(originals) < 2:
            continue
        live_verified = [item for item in originals if chosen[item]["confidence"] == "confirmed_live"]
        verified = [item for item in originals if chosen[item]["confidence"] in CONFIRMED_CONFIDENCE]
        keep = live_verified[0] if len(live_verified) == 1 else (verified[0] if len(verified) == 1 else "")
        for original in originals:
            if original == keep:
                continue
            chosen[original].update({
                "name": f"Unresolved48_{original}", "source": "semantic_collision",
                "confidence": "unresolved", "reference": "legacy",
                "reference_name": str(aligned[original]["selected"]),
            })

    global_names = {original: str(item["name"]) for original, item in chosen.items()}
    pieces: list[str] = []
    cursor = 0
    provenance: list[dict[str, object]] = []
    name_translation: list[str] = []
    for block in raw_blocks:
        pieces.append(raw_text[cursor:block.start])
        original_block = raw_text[block.start:block.end]
        raw_body = generator.body_of(raw_text, block)
        local: dict[str, str] = {}
        evidence_item = chosen[block.name]

        candidate_field_sets: list[dict[int, str]] = []
        legacy_name = str(aligned[block.name]["selected"])
        if legacy_name and legacy_name in legacy_by_name:
            candidate_field_sets.append(
                fields_from_body(generator.body_of(legacy_text, legacy_by_name[legacy_name])))
        ref_version = str(evidence_item["reference"])
        ref_name = str(evidence_item["reference_name"])
        if ref_version in reference_blocks and ref_name in reference_blocks[ref_version]:
            candidate_field_sets.append(fields_from_body(generator.body_of(
                reference_texts[ref_version], reference_blocks[ref_version][ref_name])))

        raw_fields = fields_from_body(raw_body)
        for number, raw_name in raw_fields.items():
            target = ""
            for candidate in candidate_field_sets:
                value = candidate.get(number, "")
                if semantic(value):
                    target = value
                    break
            local[raw_name] = target or f"field_{number}"

        raw_oneofs = oneofs_from_body(raw_body)
        for index, raw_name in enumerate(raw_oneofs, start=1):
            local[raw_name] = f"choice_{index}"

        if block.kind == "enum":
            for index, (raw_name, value) in enumerate(enum_values_from_body(raw_body), start=1):
                local[raw_name] = safe_enum_name(str(evidence_item["name"]), value, index)

        combined = dict(global_names)
        combined.update(local)
        generated_block = generator.replace_tokens(original_block, combined)
        if block.kind == "enum":
            generated_block = make_proto3_enum_compilable(generated_block)
        pieces.append(generated_block)
        cursor = block.end
        name_translation.append(f"{block.name} -> {evidence_item['name']}")
        provenance.append({
            "original_name": block.name,
            "generated_name": evidence_item["name"],
            "kind": block.kind,
            "cmdid": raw_defs[block.name].cmdid,
            "source": evidence_item["source"],
            "confidence": evidence_item["confidence"],
            "field_count": len(raw_fields),
        })
    pieces.append(raw_text[cursor:])
    deobf_text = "".join(pieces)

    header = (
        'syntax = "proto3";\n\npackage emu.grasscutter.net.proto48;\n\n'
        'option java_package = "emu.grasscutter.net.proto48";\n'
        'option java_outer_classname = "Proto48";\n'
        'option java_multiple_files = true;'
    )
    deobf_text = deobf_text.replace('syntax = "proto3";', header, 1)
    deobf_path = output / "deobf.proto"
    deobf_path.write_text(deobf_text, encoding="utf-8", newline="\n")
    shutil.copy2(raw_path, output / "obfuscated.proto")
    shutil.copy2(verified_names_path, output / "verified-names.json")
    (output / "nameTranslation.txt").write_text("\n".join(name_translation) + "\n", encoding="utf-8")

    generated_defs = mapper.parse_proto(deobf_path)
    mismatches: list[str] = []
    for original, raw_def in raw_defs.items():
        generated = global_names[original]
        generated_def = generated_defs.get(generated)
        if generated_def is None:
            mismatches.append(f"{original}:missing:{generated}")
            continue
        if mapper.shallow_signature(raw_def, raw_defs) != mapper.shallow_signature(generated_def, generated_defs):
            mismatches.append(f"{original}:shallow")
    if mismatches:
        raise RuntimeError(f"4.8 wire validation failed: {mismatches[:20]}")

    commands = sorted(
        ((int(definition.cmdid), original, global_names[original])
         for original, definition in raw_defs.items() if definition.cmdid is not None),
        key=lambda item: (item[0], item[2]),
    )
    if len({item[0] for item in commands}) != len(commands):
        raise RuntimeError("Duplicate native 4.8 CmdId")
    (output / "cmdid.csv").write_text(
        "name,id\n" + "".join(f"{name},{cmdid}\n" for cmdid, _original, name in commands),
        encoding="utf-8",
    )
    (output / "cmdid_original.csv").write_text(
        "name,id\n" + "".join(f"{original},{cmdid}\n" for cmdid, original, _name in commands),
        encoding="utf-8",
    )
    (output / "cmdid.json").write_text(
        json.dumps([{"name": original, "id": cmdid} for cmdid, original, _name in commands], indent=2) + "\n",
        encoding="utf-8",
    )
    (output / "cmdid_deobf.json").write_text(
        json.dumps([{"name": name, "id": cmdid} for cmdid, _original, name in commands], indent=2) + "\n",
        encoding="utf-8",
    )
    resolved_commands = [item for item in commands if not item[2].startswith("Unresolved48_")]
    unresolved_commands = [item for item in commands if item[2].startswith("Unresolved48_")]
    confirmed_commands = [
        item for item in commands
        if chosen[item[1]]["confidence"] in CONFIRMED_CONFIDENCE
    ]
    adjacent_commands_out = [
        item for item in commands
        if str(chosen[item[1]]["confidence"]).startswith("adjacent_")
    ]
    (output / "cmdid_resolved.csv").write_text(
        "name,id,original_name\n" + "".join(
            f"{name},{cmdid},{original}\n" for cmdid, original, name in resolved_commands),
        encoding="utf-8",
    )
    (output / "cmdid_unresolved.csv").write_text(
        "name,id,original_name\n" + "".join(
            f"{name},{cmdid},{original}\n" for cmdid, original, name in unresolved_commands),
        encoding="utf-8",
    )
    (output / "cmdid_confirmed.csv").write_text(
        "name,id,original_name,evidence\n" + "".join(
            f"{name},{cmdid},{original},{chosen[original]['source']}\n"
            for cmdid, original, name in confirmed_commands),
        encoding="utf-8",
    )
    (output / "cmdid_adjacent.csv").write_text(
        "name,id,original_name,evidence\n" + "".join(
            f"{name},{cmdid},{original},{chosen[original]['source']}\n"
            for cmdid, original, name in adjacent_commands_out),
        encoding="utf-8",
    )
    for class_name in ("PacketOpcodes", "PacketOpcodes48"):
        java_lines = [
            "package emu.grasscutter.net.packet;", "", f"public final class {class_name} {{",
            f"    private {class_name}() {{}}", "", "    public static final int NONE = 0;",
        ]
        java_lines.extend(
            f"    public static final int {java_identifier(name)} = {cmdid};"
            for cmdid, _original, name in commands
        )
        java_lines.append("}")
        (output / f"{class_name}.java").write_text("\n".join(java_lines) + "\n", encoding="utf-8")

    for folder in (output / "proto", output / "adjacent", output / "unimplemented"):
        if folder.exists():
            shutil.rmtree(folder)
        folder.mkdir()
    generated_text = deobf_path.read_text(encoding="utf-8")
    generated_blocks, _ = generator.source_blocks(generated_text, mapper)
    for block in generated_blocks:
        definition = generated_defs[block.name]
        imports: set[str] = set()
        for field in definition.fields:
            for type_name in (field.type_name, field.map_key):
                if not type_name:
                    continue
                short = type_name.lstrip(".").split(".")[-1]
                if short not in PRIMITIVES and short != block.name and short in generated_defs:
                    imports.add(short)
        split_header = [
            'syntax = "proto3";', "", "package emu.grasscutter.net.proto48;", "",
            'option java_package = "emu.grasscutter.net.proto48";',
            "option java_multiple_files = true;", "",
        ]
        split_header.extend(f'import "{name}.proto";' for name in sorted(imports))
        if imports:
            split_header.append("")
        content = generated_text[block.start:block.end]
        confidence = str(chosen[next(
            original for original, generated in global_names.items() if generated == block.name
        )]["confidence"])
        target_dir = output / (
            "unimplemented" if block.name.startswith("Unresolved48_")
            else "adjacent" if confidence.startswith("adjacent_")
            else "proto"
        )
        (target_dir / f"{block.name}.proto").write_text(
            "\n".join(split_header) + content + "\n", encoding="utf-8"
        )

    counts: dict[str, int] = {}
    for item in provenance:
        counts[str(item["confidence"])] = counts.get(str(item["confidence"]), 0) + 1
    summary = {
        "wire_authority": str(raw_path),
        "verified_name_authority": str(verified_names_path),
        "output": str(deobf_path),
        "sha256": hashlib.sha256(deobf_path.read_bytes()).hexdigest(),
        "definitions": len(raw_defs),
        "commands": len(commands),
        "resolved_commands": len(resolved_commands),
        "confirmed_commands": len(confirmed_commands),
        "adjacent_commands": len(adjacent_commands_out),
        "unresolved_commands": len(unresolved_commands),
        "verified_unbound_commands": unbound_commands,
        "naming_counts": counts,
        "wire_validation_mismatches": mismatches,
    }
    (output / "provenance.json").write_text(
        json.dumps({**summary, "items": provenance}, ensure_ascii=False, indent=2) + "\n",
        encoding="utf-8",
    )
    (output / "README.md").write_text(
        "# GC-Proto 4.8 (Grasscutter)\n\n"
        "本目录由 `tools/build-gc-proto48.py` 可重复生成。客户端 4.8 `Obfuscated.proto` 是唯一 wire 权威；"
        "同版本旧资料与实机结果优先，4.7/5.0 是同级相邻版本命名证据，6.6 只作辅助报告。\n\n"
        "- `deobf.proto`：完整 4.8 协议；未证明语义的定义使用 `Unresolved48_*`。\n"
        "- `PacketOpcodes.java` / `PacketOpcodes48.java`：完整且去混淆的原生 4.8 CmdId 表。\n"
        "- `cmdid_deobf.json` / `cmdid.csv`：便于工具读取的 CmdId。\n"
        f"- `cmdid_confirmed.csv`：{len(confirmed_commands)} 个有 4.8 自身强证据的 CmdId；"
        f"`cmdid_adjacent.csv`：{len(adjacent_commands_out)} 个仅有 4.7/5.0 相邻证据的 CmdId。\n"
        f"- `cmdid_resolved.csv`：{len(resolved_commands)} 个已有语义候选的 CmdId；"
        f"`cmdid_unresolved.csv`：{len(unresolved_commands)} 个仍需取证的 CmdId。\n"
        "- `proto/`：4.8 confirmed 定义；`adjacent/`：相邻版本佐证定义；"
        "`unimplemented/`：等待进一步取证的定义。\n"
        "- `provenance.json` / `evidence/`：每个名称的来源、置信度和结构报告。\n"
        "- `verified-names.json`：本机 4.8 实机或同版本 wire 已确认的 CmdId 覆盖；优先级高于结构推导。\n\n"
        f"\n当前完整覆盖 {len(raw_defs)} 个 wire 定义和 {len(commands)} 个客户端标注 CmdId；"
        f"其中 {counts.get('unresolved', 0)} 个定义仍保留稳定占位名。"
        "这里的“完整”表示 wire 结构无缺失，不冒充全部语义已经破解。\n\n"
        "`adjacent_*` 绝不等同 confirmed；禁止用跨版本 CmdId 或仅凭猜测替换 `Unresolved48_*`。\n",
        encoding="utf-8",
    )
    license_path = ref50 / "LICENSE"
    if license_path.is_file():
        shutil.copy2(license_path, output / "LICENSE")
    print(json.dumps(summary, ensure_ascii=False, indent=2))


if __name__ == "__main__":
    main()
