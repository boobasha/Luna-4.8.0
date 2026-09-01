#!/usr/bin/env python3
"""Audit the generated GC-Proto-4.8-gc tree without changing wire authority."""

from __future__ import annotations

import argparse
import csv
import hashlib
import importlib.util
import json
import re
import shutil
import subprocess
import sys
import tempfile
from collections import Counter
from pathlib import Path


FIELD_NAME_RE = re.compile(
    r"^\s*(?:(?:optional|required|repeated)\s+)?"
    r"(?:map\s*<[^>]+>|[.]?[A-Za-z_]\w*(?:[.][A-Za-z_]\w*)*)\s+"
    r"([A-Za-z_]\w*)\s*=\s*(\d+)\b"
)
ENUM_VALUE_RE = re.compile(r"^\s*([A-Za-z_]\w*)\s*=\s*(-?\d+)\b")
ONEOF_RE = re.compile(r"^\s*oneof\s+([A-Za-z_]\w*)\s*\{")
JAVA_OPCODE_RE = re.compile(r"public static final int ([A-Za-z_]\w*) = (\d+);")


def load_module(name: str, path: Path):
    spec = importlib.util.spec_from_file_location(name, path)
    if spec is None or spec.loader is None:
        raise RuntimeError(f"Cannot load {path}")
    module = importlib.util.module_from_spec(spec)
    sys.modules[name] = module
    spec.loader.exec_module(module)
    return module


def sha256(path: Path) -> str:
    return hashlib.sha256(path.read_bytes()).hexdigest()


def core_manifest(directory: Path) -> dict[str, str]:
    fixed = {
        "obfuscated.proto", "deobf.proto", "nameTranslation.txt", "cmdid.csv",
        "cmdid_original.csv", "cmdid_resolved.csv", "cmdid_unresolved.csv",
        "cmdid_confirmed.csv", "cmdid_adjacent.csv", "cmdid.json",
        "cmdid_deobf.json", "PacketOpcodes.java", "PacketOpcodes48.java",
        "verified-names.json",
    }
    paths = [path for path in directory.iterdir() if path.is_file() and path.name in fixed]
    for folder in ("proto", "adjacent", "unimplemented"):
        paths.extend((directory / folder).glob("*.proto"))
    return {path.relative_to(directory).as_posix(): sha256(path) for path in sorted(paths)}


def main() -> None:
    root = Path(__file__).resolve().parents[1]
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--directory", type=Path, default=root / "protocols/GC-Proto-4.8-gc")
    parser.add_argument("--source", type=Path, default=root / "protocols/client-4.8/Obfuscated.proto")
    parser.add_argument("--old-root", type=Path, default=root.parent / "LunaGC_4.8_work_old")
    parser.add_argument("--reproducible", action="store_true")
    args = parser.parse_args()

    directory = args.directory.resolve()
    mapper = load_module("proto_structure_map_audit48", root / "tools/proto-structure-map.py")
    generator = load_module("generate_proto48_audit48", root / "tools/generate-proto48.py")
    raw_defs = mapper.parse_proto(args.source)
    generated_defs = mapper.parse_proto(directory / "deobf.proto")
    provenance_doc = json.loads((directory / "provenance.json").read_text(encoding="utf-8"))
    items = provenance_doc["items"]
    by_original = {item["original_name"]: item for item in items}

    errors: list[str] = []
    reference_evidence: dict[str, object] = {}
    reference_pairs = {
        "4.7": (
            args.old_root / "gcproto_4.7/GC-Proto-4.7-gc-fix",
            root / "protocols/reference-inputs/gc-proto-4.7",
        ),
        "5.0": (
            args.old_root / "gcproto_5.0/GC-Proto-5.0-gc-fix",
            root / "protocols/reference-inputs/gc-proto-5.0",
        ),
    }
    for version, (old_dir, bundled_dir) in reference_pairs.items():
        file_evidence: dict[str, object] = {}
        for filename in ("obfuscated.proto", "deobf.proto"):
            old_file, bundled_file = old_dir / filename, bundled_dir / filename
            equal = old_file.is_file() and bundled_file.is_file() and sha256(old_file) == sha256(bundled_file)
            file_evidence[filename] = {
                "old_sha256": sha256(old_file) if old_file.is_file() else None,
                "bundled_sha256": sha256(bundled_file) if bundled_file.is_file() else None,
                "identical": equal,
            }
            if not equal:
                errors.append(f"bundled {version} {filename} differs from requested old reference")
        reference_evidence[version] = {
            "old_directory": str(old_dir.resolve()),
            "bundled_directory": str(bundled_dir.resolve()),
            "files": file_evidence,
            "role": "adjacent naming evidence only; never 4.8 wire authority",
        }
    if set(raw_defs) != set(by_original):
        errors.append("provenance definition set differs from native 4.8 source")

    raw_deep = mapper.deep_labels(raw_defs)
    generated_deep = mapper.deep_labels(generated_defs)
    confidence = Counter()
    kind_counts = Counter(value.kind for value in raw_defs.values())
    field_total = field_named = enum_total = enum_named = oneof_total = oneof_named = 0
    coverage_rows: list[dict[str, object]] = []

    generated_text = (directory / "deobf.proto").read_text(encoding="utf-8-sig")
    _blocks, generated_blocks = generator.source_blocks(generated_text, mapper)
    for original, raw_def in raw_defs.items():
        item = by_original.get(original)
        if item is None:
            continue
        generated_name = str(item["generated_name"])
        generated_def = generated_defs.get(generated_name)
        confidence[str(item["confidence"])] += 1
        if generated_def is None:
            errors.append(f"missing generated definition: {original} -> {generated_name}")
            continue
        if mapper.shallow_signature(raw_def, raw_defs) != mapper.shallow_signature(generated_def, generated_defs):
            errors.append(f"shallow wire mismatch: {original} -> {generated_name}")
        if raw_deep[original] != generated_deep[generated_name]:
            errors.append(f"deep wire mismatch: {original} -> {generated_name}")

        block = generated_blocks[generated_name]
        body = generator.body_of(generated_text, block)
        fields = [match.groups() for line in body.splitlines() if (match := FIELD_NAME_RE.match(line))]
        enums = [match.groups() for line in body.splitlines() if (match := ENUM_VALUE_RE.match(line))]
        oneofs = [match.group(1) for line in body.splitlines() if (match := ONEOF_RE.match(line))]
        named_fields = sum(not name.startswith("field_") for name, _number in fields)
        named_enums = sum("_VALUE_" not in name for name, _number in enums)
        named_oneofs = sum(not name.startswith("choice_") for name in oneofs)
        field_total += len(fields)
        field_named += named_fields
        enum_total += len(enums)
        enum_named += named_enums
        oneof_total += len(oneofs)
        oneof_named += named_oneofs
        coverage_rows.append({
            "original_name": original,
            "generated_name": generated_name,
            "kind": raw_def.kind,
            "cmdid": "" if raw_def.cmdid is None else raw_def.cmdid,
            "confidence": item["confidence"],
            "source": item["source"],
            "fields": len(fields), "named_fields": named_fields,
            "enum_values": len(enums), "named_enum_values": named_enums,
            "oneofs": len(oneofs), "named_oneofs": named_oneofs,
        })

    raw_commands = {definition.cmdid: name for name, definition in raw_defs.items() if definition.cmdid is not None}
    if len(raw_commands) != sum(definition.cmdid is not None for definition in raw_defs.values()):
        errors.append("duplicate CmdId in native 4.8 source")
    csv_rows = list(csv.DictReader((directory / "cmdid.csv").open(encoding="utf-8-sig", newline="")))
    csv_commands = {int(row["id"]): row["name"] for row in csv_rows}
    expected_commands = {
        int(definition.cmdid): str(by_original[name]["generated_name"])
        for name, definition in raw_defs.items() if definition.cmdid is not None
    }
    if csv_commands != expected_commands:
        errors.append("cmdid.csv differs from provenance/native source")
    for java_name in ("PacketOpcodes.java", "PacketOpcodes48.java"):
        java_commands = {int(value): name for name, value in JAVA_OPCODE_RE.findall((directory / java_name).read_text(encoding="utf-8"))}
        java_commands.pop(0, None)
        if java_commands != expected_commands:
            errors.append(f"{java_name} differs from cmdid.csv")

    split_files = (
        list((directory / "proto").glob("*.proto"))
        + list((directory / "adjacent").glob("*.proto"))
        + list((directory / "unimplemented").glob("*.proto"))
    )
    split_names = {path.stem for path in split_files}
    if split_names != set(generated_defs) or len(split_files) != len(generated_defs):
        errors.append("split proto tree does not contain exactly one file per definition")

    reproducible = None
    if args.reproducible:
        with tempfile.TemporaryDirectory(prefix="gcproto48-audit-") as temp:
            rebuilt = Path(temp) / "GC-Proto-4.8-gc"
            result = subprocess.run(
                [sys.executable, str(root / "tools/build-gc-proto48.py"), "--output", str(rebuilt)],
                cwd=root, capture_output=True, text=True,
            )
            if result.returncode:
                errors.append("rebuild failed: " + result.stderr[-1000:])
                reproducible = False
            else:
                current_manifest = core_manifest(directory)
                rebuilt_manifest = core_manifest(rebuilt)
                reproducible = current_manifest == rebuilt_manifest
                if not reproducible:
                    errors.append("rebuild core manifest differs from checked-in output")

    protoc_path = shutil.which("protoc")
    if protoc_path:
        descriptor = Path(tempfile.gettempdir()) / "gcproto48-quality.pb"
        completed = subprocess.run(
            [protoc_path, f"--proto_path={directory}", f"--descriptor_set_out={descriptor}", "deobf.proto"],
            cwd=directory, capture_output=True, text=True,
        )
        protoc = {"status": "passed" if completed.returncode == 0 else "failed", "executable": protoc_path}
        if completed.returncode:
            errors.append("protoc validation failed: " + completed.stderr[-1000:])
    else:
        protoc = {"status": "unavailable", "reason": "protoc not found on PATH"}

    command_confidence = Counter(
        str(by_original[name]["confidence"])
        for name, definition in raw_defs.items() if definition.cmdid is not None
    )
    report = {
        "wire_authority": str(args.source.resolve()),
        "adjacent_reference_evidence": reference_evidence,
        "directory": str(directory),
        "definitions": len(raw_defs), "messages": kind_counts["message"], "enums": kind_counts["enum"],
        "commands": len(raw_commands),
        "definition_confidence": dict(sorted(confidence.items())),
        "command_confidence": dict(sorted(command_confidence.items())),
        "fields": {"total": field_total, "semantic": field_named, "placeholder": field_total - field_named},
        "enum_values": {"total": enum_total, "semantic": enum_named, "placeholder": enum_total - enum_named},
        "oneofs": {"total": oneof_total, "semantic": oneof_named, "placeholder": oneof_total - oneof_named},
        "split_proto_files": len(split_files), "reproducible": reproducible,
        "protoc": protoc,
        "errors": errors,
    }
    (directory / "quality-report.json").write_text(json.dumps(report, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    with (directory / "quality-coverage.tsv").open("w", encoding="utf-8", newline="") as handle:
        writer = csv.DictWriter(handle, fieldnames=list(coverage_rows[0]), delimiter="\t", lineterminator="\n")
        writer.writeheader(); writer.writerows(coverage_rows)
    lines = [
        "# GC-Proto 4.8 质量审计", "",
        f"- Wire 权威：`{args.source.resolve()}`", f"- 定义：{len(raw_defs)}（message {kind_counts['message']} / enum {kind_counts['enum']}）",
        f"- CmdId：{len(raw_commands)}，无重复。", f"- 字段语义覆盖：{field_named}/{field_total}；枚举值：{enum_named}/{enum_total}；oneof：{oneof_named}/{oneof_total}。",
        f"- 拆分 proto：{len(split_files)} 个，与完整定义一一对应。", f"- 可重复生成：{reproducible if reproducible is not None else '未执行（加 --reproducible）'}。",
        f"- protoc：{protoc['status']}。", "",
        "## 证据分层", "",
    ]
    lines.extend(f"- `{key}`：{value} 个定义" for key, value in sorted(confidence.items()))
    lines += ["", "`adjacent_*` 只表示 4.7/5.0 相邻版本一致佐证，不属于 4.8 confirmed。", "", "## 校验结果", ""]
    lines.extend(["- 通过：结构、CmdId 表、Java 常量表和拆分目录一致。"] if not errors else [f"- 错误：{error}" for error in errors])
    (directory / "QUALITY.md").write_text("\n".join(lines) + "\n", encoding="utf-8")
    print(json.dumps(report, ensure_ascii=False, indent=2))
    if errors:
        raise SystemExit(1)


if __name__ == "__main__":
    main()
