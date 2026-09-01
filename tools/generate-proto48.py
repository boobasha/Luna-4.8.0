#!/usr/bin/env python3
"""Generate a namespaced 4.8 proto while keeping the raw 4.8 dump authoritative.

Wire declarations are copied from protocols/client-4.8/Obfuscated.proto.  The
legacy same-version deobf contributes names only after structural validation.
"""

from __future__ import annotations

import argparse
import hashlib
import importlib.util
import json
import re
import shutil
import subprocess
import sys
from dataclasses import dataclass
from pathlib import Path


IDENTIFIER_RE = re.compile(r"\b[A-Za-z_]\w*\b")
ONEOF_RE = re.compile(r"^\s*oneof\s+([A-Za-z_]\w*)\s*\{")
ENUM_NAMED_VALUE_RE = re.compile(r"^\s*([A-Za-z_]\w*)\s*=\s*(-?\d+)\b")


@dataclass(frozen=True)
class SourceBlock:
    kind: str
    name: str
    start: int
    end: int
    brace: int
    close: int


def load_mapper(tool_path: Path):
    spec = importlib.util.spec_from_file_location("proto_structure_map", tool_path)
    if spec is None or spec.loader is None:
        raise RuntimeError(f"Cannot load mapping helper: {tool_path}")
    module = importlib.util.module_from_spec(spec)
    sys.modules[spec.name] = module
    spec.loader.exec_module(module)
    return module


def source_blocks(text: str, mapper) -> tuple[list[SourceBlock], dict[str, SourceBlock]]:
    blocks: list[SourceBlock] = []
    cursor = 0
    while match := mapper.DEF_RE.search(text, cursor):
        brace = text.find("{", match.start(), match.end() + 1)
        close = mapper.matching_brace(text, brace)
        block = SourceBlock(
            kind=match.group(1), name=match.group(2), start=match.start(),
            end=close + 1, brace=brace, close=close,
        )
        blocks.append(block)
        cursor = close + 1
    return blocks, {block.name: block for block in blocks}


def body_of(text: str, block: SourceBlock) -> str:
    return text[block.brace + 1:block.close]


def field_names(body: str, mapper) -> dict[int, str]:
    result: dict[int, str] = {}
    for line in body.splitlines():
        if match := mapper.MAP_RE.match(line):
            result[int(match.group(5))] = match.group(4)
        elif match := mapper.FIELD_RE.match(line):
            result[int(match.group(4))] = match.group(3)
    return result


def enum_names(body: str) -> list[tuple[int, str]]:
    result: list[tuple[int, str]] = []
    for line in body.splitlines():
        if match := ENUM_NAMED_VALUE_RE.match(line):
            result.append((int(match.group(2)), match.group(1)))
    return result


def oneof_names(body: str) -> list[str]:
    return [
        match.group(1) for line in body.splitlines()
        if (match := ONEOF_RE.match(line))
    ]


def add_pair(mapping: dict[str, str], source: str, target: str, context: str) -> None:
    if source == target:
        return
    previous = mapping.get(source)
    if previous is not None and previous != target:
        raise ValueError(
            f"Conflicting token rename in {context}: {source} -> {previous} / {target}"
        )
    mapping[source] = target


def replace_tokens(text: str, mapping: dict[str, str]) -> str:
    return IDENTIFIER_RE.sub(lambda match: mapping.get(match.group(0), match.group(0)), text)


def align_definitions(proto48: dict, legacy: dict, mapper) -> dict[str, dict[str, object]]:
    shallow48 = {name: mapper.shallow_signature(item, proto48) for name, item in proto48.items()}
    shallow_legacy = {
        name: mapper.shallow_signature(item, legacy) for name, item in legacy.items()
    }
    deep48 = mapper.deep_labels(proto48)
    deep_legacy = mapper.deep_labels(legacy)
    deep_index48 = mapper.index_by(deep48)
    deep_index_legacy = mapper.index_by(deep_legacy)
    cmd_index_legacy: dict[int, list[str]] = {}
    for name, definition in legacy.items():
        if definition.cmdid is not None:
            cmd_index_legacy.setdefault(definition.cmdid, []).append(name)

    aligned: dict[str, dict[str, object]] = {}
    for name, definition in proto48.items():
        selected = ""
        status = "ambiguous"
        candidates: list[str] = []
        if definition.cmdid is not None:
            candidates = cmd_index_legacy.get(definition.cmdid, [])
            if len(candidates) == 1 and shallow48[name] == shallow_legacy[candidates[0]]:
                selected = candidates[0]
                status = "exact"
        elif name in legacy and shallow48[name] == shallow_legacy[name]:
            selected = name
            candidates = [name]
            status = "exact"
        else:
            candidates = deep_index_legacy.get(deep48[name], [])
            if len(candidates) == 1 and len(deep_index48[deep48[name]]) == 1:
                selected = candidates[0]
                status = "deep_unique"
        aligned[name] = {"status": status, "selected": selected, "candidates": candidates}
    return aligned


def generate(args: argparse.Namespace) -> dict[str, object]:
    mapper = load_mapper(Path(__file__).with_name("proto-structure-map.py"))
    raw_text = args.proto48.read_text(encoding="utf-8-sig")
    legacy_text = args.legacy48.read_text(encoding="utf-8-sig")
    proto48 = mapper.parse_proto(args.proto48)
    legacy = mapper.parse_proto(args.legacy48)
    aligned = align_definitions(proto48, legacy, mapper)
    raw_blocks, raw_by_name = source_blocks(raw_text, mapper)
    _legacy_blocks, legacy_by_name = source_blocks(legacy_text, mapper)

    generated_names: dict[str, str] = {}
    provenance: list[dict[str, object]] = []
    unresolved_count = 0
    for original, evidence in aligned.items():
        status = str(evidence["status"])
        selected = str(evidence["selected"])
        if status in {"exact", "deep_unique"} and selected:
            generated = selected
            source = "legacy_4.8_structurally_validated"
            confidence = "exact" if status == "exact" else "deep_unique"
        else:
            generated = f"Unresolved48_{original}"
            source = "stable_placeholder"
            confidence = "unresolved_ambiguous"
            unresolved_count += 1
        generated_names[original] = generated
        provenance.append({
            "original_name": original,
            "generated_name": generated,
            "kind": proto48[original].kind,
            "cmdid": proto48[original].cmdid,
            "naming_source": source,
            "confidence": confidence,
            "legacy_candidates": evidence["candidates"],
            "semantic_name_changed": original != generated,
        })

    duplicates: dict[str, list[str]] = {}
    for original, generated in generated_names.items():
        duplicates.setdefault(generated, []).append(original)
    collisions = {name: values for name, values in duplicates.items() if len(values) > 1}
    if collisions:
        raise ValueError(f"Generated definition-name collisions: {collisions}")

    pieces: list[str] = []
    cursor = 0
    local_rename_count = 0
    for block in raw_blocks:
        pieces.append(raw_text[cursor:block.start])
        original_block = raw_text[block.start:block.end]
        evidence = aligned[block.name]
        selected = str(evidence["selected"])
        local: dict[str, str] = {}
        if selected:
            legacy_block = legacy_by_name[selected]
            raw_body = body_of(raw_text, block)
            legacy_body = body_of(legacy_text, legacy_block)
            if block.kind == "message":
                raw_fields = field_names(raw_body, mapper)
                legacy_fields = field_names(legacy_body, mapper)
                for number in sorted(raw_fields.keys() & legacy_fields.keys()):
                    add_pair(local, raw_fields[number], legacy_fields[number], block.name)
                raw_oneofs = oneof_names(raw_body)
                legacy_oneofs = oneof_names(legacy_body)
                if len(raw_oneofs) == len(legacy_oneofs):
                    for source, target in zip(raw_oneofs, legacy_oneofs):
                        add_pair(local, source, target, block.name)
            else:
                raw_values = enum_names(raw_body)
                legacy_values = enum_names(legacy_body)
                if [value for value, _ in raw_values] == [value for value, _ in legacy_values]:
                    for (_value, source), (_same_value, target) in zip(raw_values, legacy_values):
                        add_pair(local, source, target, block.name)

        combined = dict(local)
        for source, target in generated_names.items():
            add_pair(combined, source, target, block.name)
        local_rename_count += len(local)
        pieces.append(replace_tokens(original_block, combined))
        cursor = block.end
    pieces.append(raw_text[cursor:])
    generated_text = "".join(pieces)

    options = (
        '\npackage emu.grasscutter.net.proto48;\n\n'
        'option java_package = "emu.grasscutter.net.proto48";\n'
        'option java_outer_classname = "Proto48";\n'
        'option java_multiple_files = true;\n'
    )
    syntax_line = 'syntax = "proto3";'
    if syntax_line not in generated_text:
        raise ValueError("Input proto3 syntax declaration not found")
    generated_text = generated_text.replace(syntax_line, syntax_line + options, 1)

    args.output.parent.mkdir(parents=True, exist_ok=True)
    args.output.write_text(generated_text, encoding="utf-8", newline="\n")

    generated_defs = mapper.parse_proto(args.output)
    shallow_generated = {
        name: mapper.shallow_signature(item, generated_defs)
        for name, item in generated_defs.items()
    }
    deep_original = mapper.deep_labels(proto48)
    deep_generated = mapper.deep_labels(generated_defs)
    wire_mismatches: list[str] = []
    for original, generated in generated_names.items():
        before = proto48[original]
        after = generated_defs.get(generated)
        if after is None or before.kind != after.kind or before.cmdid != after.cmdid:
            wire_mismatches.append(original)
            continue
        if mapper.shallow_signature(before, proto48) != shallow_generated[generated]:
            wire_mismatches.append(original)
            continue
        if deep_original[original] != deep_generated[generated]:
            wire_mismatches.append(original)

    status_counts: dict[str, int] = {}
    for item in provenance:
        key = str(item["confidence"])
        status_counts[key] = status_counts.get(key, 0) + 1
    protoc_path = shutil.which("protoc")
    if protoc_path:
        completed = subprocess.run(
            [
                protoc_path,
                f"--proto_path={args.output.parent}",
                "--descriptor_set_out=NUL",
                args.output.name,
            ],
            cwd=args.output.parent,
            capture_output=True,
            text=True,
            encoding="utf-8",
            errors="replace",
            check=False,
        )
        protoc_result = {
            "status": "passed" if completed.returncode == 0 else "failed",
            "executable": protoc_path,
            "exit_code": completed.returncode,
            "stderr": completed.stderr.strip(),
        }
    else:
        protoc_result = {
            "status": "unavailable",
            "reason": "protoc was not found on PATH or in the inspected local caches",
        }

    summary = {
        "wire_authority": str(args.proto48.resolve()),
        "naming_evidence_only": str(args.legacy48.resolve()),
        "output": str(args.output.resolve()),
        "output_sha256": hashlib.sha256(generated_text.encode("utf-8")).hexdigest(),
        "java_package": "emu.grasscutter.net.proto48",
        "definition_count": len(generated_defs),
        "command_count": sum(item.cmdid is not None for item in generated_defs.values()),
        "naming_counts": status_counts,
        "semantic_definition_rename_count": sum(
            bool(item["semantic_name_changed"]) for item in provenance
        ),
        "local_field_enum_oneof_rename_count": local_rename_count,
        "unresolved_count": unresolved_count,
        "unresolved_original_names": [
            str(item["original_name"]) for item in provenance
            if item["confidence"] == "unresolved_ambiguous"
        ],
        "wire_validation_mismatch_count": len(wire_mismatches),
        "wire_validation_mismatches": wire_mismatches,
        "protoc": protoc_result,
        "definitions": provenance,
    }
    args.provenance.write_text(
        json.dumps(summary, ensure_ascii=False, indent=2) + "\n", encoding="utf-8"
    )
    return summary


def main() -> None:
    root = Path(__file__).resolve().parents[1]
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--proto48", type=Path,
                        default=root / "protocols/client-4.8/Obfuscated.proto")
    parser.add_argument(
        "--legacy48", type=Path,
        default=root.parent / "LunaGC_4.8_work_old/gcproto_4.8/GC-Proto-4.8-gc-fix/deobf.proto",
    )
    parser.add_argument(
        "--output", type=Path,
        default=root / "protocols/generated/Deobfuscated-4.8.generated.proto",
    )
    parser.add_argument(
        "--provenance", type=Path,
        default=root / "protocols/generated/Deobfuscated-4.8.provenance.json",
    )
    args = parser.parse_args()
    summary = generate(args)
    printable = {key: value for key, value in summary.items() if key != "definitions"}
    print(json.dumps(printable, ensure_ascii=False, indent=2))


if __name__ == "__main__":
    main()
