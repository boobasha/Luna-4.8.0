#!/usr/bin/env python3
"""Build a conservative structural mapping from the 4.8 obfuscated proto to 6.6.

The tool is intentionally read-only with respect to its inputs.  It emits reports,
not generated Java/proto source, because a structural collision must not silently
become a protocol definition.
"""

from __future__ import annotations

import argparse
import csv
import hashlib
import json
import re
from dataclasses import dataclass, field
from pathlib import Path


PRIMITIVES = {
    "double", "float", "int32", "int64", "uint32", "uint64", "sint32",
    "sint64", "fixed32", "fixed64", "sfixed32", "sfixed64", "bool",
    "string", "bytes",
}
DEF_RE = re.compile(r"\b(message|enum)\s+([A-Za-z_]\w*)\s*\{")
CMD_RE = re.compile(r"//\s*CmdI[Dd]\s*:\s*(-|\d+)")
FIELD_RE = re.compile(
    r"^\s*(?:(optional|required|repeated)\s+)?"
    r"([.]?[A-Za-z_]\w*(?:[.][A-Za-z_]\w*)*)\s+"
    r"([A-Za-z_]\w*)\s*=\s*(\d+)\b"
)
MAP_RE = re.compile(
    r"^\s*(?:(optional|required|repeated)\s+)?map\s*<\s*"
    r"([.]?[A-Za-z_]\w*(?:[.][A-Za-z_]\w*)*)\s*,\s*"
    r"([.]?[A-Za-z_]\w*(?:[.][A-Za-z_]\w*)*)\s*>\s+"
    r"([A-Za-z_]\w*)\s*=\s*(\d+)\b"
)
ENUM_VALUE_RE = re.compile(r"^\s*[A-Za-z_]\w*\s*=\s*(-?\d+)\b")


@dataclass(frozen=True)
class ProtoField:
    number: int
    cardinality: str
    type_name: str
    map_key: str | None = None


@dataclass
class ProtoDef:
    kind: str
    name: str
    cmdid: int | None
    fields: list[ProtoField] = field(default_factory=list)
    enum_values: list[int] = field(default_factory=list)


def matching_brace(text: str, opening: int) -> int:
    depth = 0
    for index in range(opening, len(text)):
        if text[index] == "{":
            depth += 1
        elif text[index] == "}":
            depth -= 1
            if depth == 0:
                return index
    raise ValueError(f"Unclosed brace at byte/character offset {opening}")


def parse_proto(path: Path) -> dict[str, ProtoDef]:
    text = path.read_text(encoding="utf-8-sig")
    definitions: dict[str, ProtoDef] = {}
    cursor = 0
    previous_end = 0
    while match := DEF_RE.search(text, cursor):
        # Only accept top-level definitions. A nested match is skipped when it is
        # found before the closing brace of the current definition.
        brace = text.find("{", match.start(), match.end() + 1)
        end = matching_brace(text, brace)
        prefix = text[previous_end:match.start()]
        cmd_matches = list(CMD_RE.finditer(prefix))
        cmdid = None
        if cmd_matches and cmd_matches[-1].group(1) != "-":
            cmdid = int(cmd_matches[-1].group(1))

        kind, name = match.group(1), match.group(2)
        body = text[brace + 1:end]
        definition = ProtoDef(kind=kind, name=name, cmdid=cmdid)
        if kind == "message":
            for line in body.splitlines():
                # Nested declarations are rare in these dumps; their declaration
                # lines cannot match a field and are therefore harmless here.
                map_match = MAP_RE.match(line)
                if map_match:
                    card, key, value, _field_name, number = map_match.groups()
                    definition.fields.append(
                        ProtoField(int(number), card or "singular", value, key)
                    )
                    continue
                field_match = FIELD_RE.match(line)
                if field_match:
                    card, type_name, _field_name, number = field_match.groups()
                    definition.fields.append(
                        ProtoField(int(number), card or "singular", type_name)
                    )
        else:
            for line in body.splitlines():
                if value_match := ENUM_VALUE_RE.match(line):
                    definition.enum_values.append(int(value_match.group(1)))

        definitions[name] = definition
        cursor = end + 1
        previous_end = cursor
    return definitions


def parse_translations(path: Path) -> dict[str, str]:
    translations: dict[str, str] = {}
    for raw_line in path.read_text(encoding="utf-8-sig").splitlines():
        if not raw_line or "⇨" not in raw_line:
            continue
        source, target = raw_line.split("⇨", 1)
        if source and target:
            translations[source] = target
    return translations


def type_class(type_name: str, definitions: dict[str, ProtoDef]) -> str:
    short = type_name.lstrip(".").split(".")[-1]
    if short in PRIMITIVES:
        return short
    definition = definitions.get(short)
    return definition.kind if definition else "external"


def shallow_signature(definition: ProtoDef, definitions: dict[str, ProtoDef]) -> str:
    if definition.kind == "enum":
        return "enum|" + ",".join(map(str, sorted(definition.enum_values)))
    parts = []
    for item in sorted(definition.fields, key=lambda value: value.number):
        value_type = type_class(item.type_name, definitions)
        if item.map_key:
            key_type = type_class(item.map_key, definitions)
            rendered = f"map<{key_type},{value_type}>"
        else:
            rendered = value_type
        parts.append(f"{item.number}:{item.cardinality}:{rendered}")
    return "message|" + ";".join(parts)


def deep_labels(definitions: dict[str, ProtoDef], rounds: int = 6) -> dict[str, str]:
    labels = {
        name: hashlib.sha256(shallow_signature(value, definitions).encode()).hexdigest()
        for name, value in definitions.items()
    }
    for _ in range(rounds):
        next_labels: dict[str, str] = {}
        for name, definition in definitions.items():
            if definition.kind == "enum":
                material = shallow_signature(definition, definitions)
            else:
                parts = []
                for item in sorted(definition.fields, key=lambda value: value.number):
                    short = item.type_name.lstrip(".").split(".")[-1]
                    value_label = labels.get(short, type_class(item.type_name, definitions))
                    if item.map_key:
                        key_short = item.map_key.lstrip(".").split(".")[-1]
                        key_label = labels.get(key_short, type_class(item.map_key, definitions))
                        rendered = f"map<{key_label},{value_label}>"
                    else:
                        rendered = value_label
                    parts.append(f"{item.number}:{item.cardinality}:{rendered}")
                material = "message|" + ";".join(parts)
            next_labels[name] = hashlib.sha256(material.encode()).hexdigest()
        labels = next_labels
    return labels


def index_by(values: dict[str, str]) -> dict[str, list[str]]:
    result: dict[str, list[str]] = {}
    for name, value in values.items():
        result.setdefault(value, []).append(name)
    return result


def command_kind(name: str) -> str:
    for suffix in ("Req", "Rsp", "Notify"):
        if name.endswith(suffix):
            return suffix
    return "Other"


def build_semantic_lookup(
    obfuscated: dict[str, ProtoDef],
    deobfuscated: dict[str, ProtoDef],
    translations: dict[str, str],
) -> tuple[dict[str, str], dict[str, int]]:
    """Resolve 6.6 names and record which source supplied the resolution."""
    deobf_by_cmdid: dict[int, list[str]] = {}
    for name, definition in deobfuscated.items():
        if definition.cmdid is not None:
            deobf_by_cmdid.setdefault(definition.cmdid, []).append(name)

    result: dict[str, str] = {}
    sources = {"translation_file": 0, "same_name": 0, "unique_cmdid": 0, "unresolved": 0}
    for name, definition in obfuscated.items():
        translated = translations.get(name)
        if translated and translated in deobfuscated:
            result[name] = translated
            sources["translation_file"] += 1
        elif name in deobfuscated:
            result[name] = name
            sources["same_name"] += 1
        elif definition.cmdid is not None and len(deobf_by_cmdid.get(definition.cmdid, [])) == 1:
            result[name] = deobf_by_cmdid[definition.cmdid][0]
            sources["unique_cmdid"] += 1
        else:
            result[name] = translated or name
            sources["unresolved"] += 1
    return result, sources


CRITICAL_PATTERNS = {
    "login": ("login", "token"),
    "scene": ("enterscene", "sceneinit", "scenetime", "sceneentity", "scenearea"),
    "map": ("mapmark", "maparea", "scenepoint", "pointunlock", "getscenearea"),
    "teleport": ("teleport", "transtopoint"),
    "inventory": ("store", "inventory", "item"),
    "team": ("team", "avatar"),
    "interaction": ("interact", "gadget", "widget"),
    "stamina": ("stamina", "motion"),
}


def looks_semantic(name: str) -> bool:
    return bool(name) and not bool(re.fullmatch(r"[A-Z]{6,}", name))


def critical_categories(*names: str) -> list[str]:
    searchable = " ".join(name.lower() for name in names if looks_semantic(name))
    return [
        category for category, patterns in CRITICAL_PATTERNS.items()
        if any(pattern in searchable for pattern in patterns)
    ]


def build_legacy_validation(
    legacy_path: Path,
    output_dir: Path,
    proto48: dict[str, ProtoDef],
    shallow48: dict[str, str],
    deep48: dict[str, str],
    mapping66_rows: list[dict[str, object]],
) -> dict[str, object]:
    legacy = parse_proto(legacy_path)
    shallow_legacy = {
        name: shallow_signature(item, legacy) for name, item in legacy.items()
    }
    deep_legacy = deep_labels(legacy)
    shallow_index_legacy = index_by(shallow_legacy)
    deep_index_legacy = index_by(deep_legacy)
    deep_index48 = index_by(deep48)
    cmd_index_legacy: dict[int, list[str]] = {}
    for name, definition in legacy.items():
        if definition.cmdid is not None:
            cmd_index_legacy.setdefault(definition.cmdid, []).append(name)

    map66_by_name48 = {str(row["name_4_8"]): row for row in mapping66_rows}
    rows: list[dict[str, object]] = []
    status_counts = {"exact": 0, "deep_unique": 0, "ambiguous": 0, "mismatch": 0}
    crosscheck_counts: dict[str, int] = {}

    for name48, definition48 in proto48.items():
        status = "mismatch"
        method = "no_candidate"
        candidates: list[str] = []
        selected = ""

        if definition48.cmdid is not None:
            candidates = cmd_index_legacy.get(definition48.cmdid, [])
            if len(candidates) == 1:
                selected = candidates[0]
                if shallow48[name48] == shallow_legacy[selected]:
                    status = "exact"
                    method = "unique_cmdid_and_structure"
                else:
                    status = "mismatch"
                    method = "unique_cmdid_structure_mismatch"
            elif len(candidates) > 1:
                status = "ambiguous"
                method = "duplicate_cmdid"
        elif name48 in legacy:
            candidates = [name48]
            selected = name48
            if shallow48[name48] == shallow_legacy[name48]:
                status = "exact"
                method = "same_name_and_structure"
            else:
                status = "mismatch"
                method = "same_name_structure_mismatch"
        else:
            candidates = deep_index_legacy.get(deep48[name48], [])
            if len(candidates) == 1 and len(deep_index48[deep48[name48]]) == 1:
                selected = candidates[0]
                status = "deep_unique"
                method = "reciprocal_deep_structure"
            elif candidates:
                status = "ambiguous"
                method = "deep_structure_collision"

        status_counts[status] += 1
        legacy_semantic = selected if looks_semantic(selected) else ""
        row66 = map66_by_name48.get(name48, {})
        semantic66 = str(row66.get("name_6_6_semantic", ""))
        if not looks_semantic(semantic66):
            semantic66 = ""

        if legacy_semantic and semantic66:
            crosscheck = "agree" if legacy_semantic == semantic66 else "semantic_conflict"
        elif legacy_semantic:
            crosscheck = "legacy_only"
        elif semantic66:
            crosscheck = "6.6_only"
        else:
            crosscheck = "no_semantic_name"
        crosscheck_counts[crosscheck] = crosscheck_counts.get(crosscheck, 0) + 1
        categories = critical_categories(legacy_semantic, semantic66)

        legacy_definition = legacy.get(selected) if selected else None
        rows.append({
            "status": status,
            "method": method,
            "kind": definition48.kind,
            "name_4_8_obfuscated": name48,
            "cmdid_4_8": definition48.cmdid if definition48.cmdid is not None else "",
            "legacy_4_8_name": selected,
            "legacy_4_8_cmdid": (
                legacy_definition.cmdid
                if legacy_definition and legacy_definition.cmdid is not None else ""
            ),
            "candidate_count": len(candidates),
            "legacy_candidates": " | ".join(candidates),
            "legacy_semantic_name": legacy_semantic,
            "semantic_6_6_candidate": semantic66,
            "semantic_6_6_status": row66.get("status", ""),
            "semantic_crosscheck": crosscheck,
            "critical_categories": " | ".join(categories),
            "shallow_hash": hashlib.sha256(shallow48[name48].encode()).hexdigest()[:16],
            "deep_hash": deep48[name48][:16],
        })

    report_path = output_dir / "legacy-4.8-validation.tsv"
    with report_path.open("w", encoding="utf-8", newline="") as output:
        writer = csv.DictWriter(output, fieldnames=list(rows[0]), delimiter="\t")
        writer.writeheader()
        writer.writerows(rows)

    critical = [row for row in rows if row["critical_categories"]]
    critical_path = output_dir / "critical-4.8-crosscheck.tsv"
    with critical_path.open("w", encoding="utf-8", newline="") as output:
        writer = csv.DictWriter(output, fieldnames=list(rows[0]), delimiter="\t")
        writer.writeheader()
        writer.writerows(critical)

    summary = {
        "legacy_input": str(legacy_path.resolve()),
        "legacy_definition_count": len(legacy),
        "legacy_command_count": sum(item.cmdid is not None for item in legacy.values()),
        "validation_counts": status_counts,
        "semantic_crosscheck_counts": crosscheck_counts,
        "critical_row_count": len(critical),
        "critical_category_counts": {
            category: sum(
                category in str(row["critical_categories"]).split(" | ") for row in critical
            ) for category in CRITICAL_PATTERNS
        },
        "critical_evidence_counts": {
            category: {
                "legacy_named": sum(
                    category in str(row["critical_categories"]).split(" | ")
                    and bool(row["legacy_semantic_name"])
                    for row in critical
                ),
                "6_6_candidate_only": sum(
                    category in str(row["critical_categories"]).split(" | ")
                    and not bool(row["legacy_semantic_name"])
                    and bool(row["semantic_6_6_candidate"])
                    for row in critical
                ),
                "semantic_agree": sum(
                    category in str(row["critical_categories"]).split(" | ")
                    and row["semantic_crosscheck"] == "agree"
                    for row in critical
                ),
                "semantic_conflict": sum(
                    category in str(row["critical_categories"]).split(" | ")
                    and row["semantic_crosscheck"] == "semantic_conflict"
                    for row in critical
                ),
            } for category in CRITICAL_PATTERNS
        },
        "notes": [
            "legacy deobf is validation evidence only, never production authority",
            "exact requires a unique same CmdId plus equal shallow structure, or same-name equal structure for non-command definitions",
            "deep_unique is reciprocal-unique structural matching for definitions without CmdId",
            "mismatch includes missing candidates and same-CmdId structure differences",
        ],
    }
    summary_path = output_dir / "legacy-4.8-validation-summary.json"
    summary_path.write_text(
        json.dumps(summary, ensure_ascii=False, indent=2) + "\n", encoding="utf-8"
    )
    return summary


def build_reports(args: argparse.Namespace) -> dict[str, object]:
    proto48 = parse_proto(args.proto48)
    obf66 = parse_proto(args.obf66)
    deobf66 = parse_proto(args.deobf66)
    translations = parse_translations(args.translations)
    semantic66, semantic_sources = build_semantic_lookup(obf66, deobf66, translations)

    shallow48 = {name: shallow_signature(item, proto48) for name, item in proto48.items()}
    shallow66 = {name: shallow_signature(item, obf66) for name, item in obf66.items()}
    deep48 = deep_labels(proto48)
    deep66 = deep_labels(obf66)
    shallow_index66 = index_by(shallow66)
    deep_index66 = index_by(deep66)
    shallow_index48 = index_by(shallow48)
    deep_index48 = index_by(deep48)

    rows: list[dict[str, object]] = []
    counters = {"direct_name": 0, "deep_unique": 0, "shallow_unique": 0,
                "ambiguous": 0, "unmatched": 0}
    for name48, definition48 in proto48.items():
        candidates: list[str] = []
        method = "unmatched"
        if name48 in obf66 and shallow48[name48] == shallow66[name48]:
            candidates = [name48]
            method = "direct_name"
        else:
            deep_candidates = deep_index66.get(deep48[name48], [])
            if len(deep_candidates) == 1 and len(deep_index48[deep48[name48]]) == 1:
                candidates = deep_candidates
                method = "deep_unique"
            else:
                shallow_candidates = shallow_index66.get(shallow48[name48], [])
                if (len(shallow_candidates) == 1
                        and len(shallow_index48[shallow48[name48]]) == 1):
                    candidates = shallow_candidates
                    method = "shallow_unique"
                elif shallow_candidates or deep_candidates:
                    candidates = shallow_candidates or deep_candidates
                    method = "ambiguous"

        counters[method] += 1
        selected = (
            candidates[0]
            if len(candidates) == 1 and method in {"direct_name", "deep_unique", "shallow_unique"}
            else ""
        )
        semantic = semantic66.get(selected, selected) if selected else ""
        semantic_candidates = [semantic66.get(value, value) for value in candidates]
        definition66 = obf66.get(selected) if selected else None
        rows.append({
            "status": method,
            "kind": definition48.kind,
            "name_4_8": name48,
            "cmdid_4_8": definition48.cmdid if definition48.cmdid is not None else "",
            "name_6_6_obfuscated": selected,
            "name_6_6_semantic": semantic,
            "semantic_kind": command_kind(semantic),
            "cmdid_6_6": definition66.cmdid if definition66 and definition66.cmdid is not None else "",
            "candidate_count": len(candidates),
            "semantic_candidates": " | ".join(semantic_candidates),
            "shallow_hash": hashlib.sha256(shallow48[name48].encode()).hexdigest()[:16],
            "deep_hash": deep48[name48][:16],
        })

    args.output.mkdir(parents=True, exist_ok=True)
    mapping_path = args.output / "mapping-4.8-to-6.6.tsv"
    with mapping_path.open("w", encoding="utf-8", newline="") as output:
        writer = csv.DictWriter(output, fieldnames=list(rows[0]), delimiter="\t")
        writer.writeheader()
        writer.writerows(rows)

    commands = [row for row in rows if row["cmdid_4_8"] != ""]
    command_path = args.output / "cmdid-4.8-structural.tsv"
    with command_path.open("w", encoding="utf-8", newline="") as output:
        writer = csv.DictWriter(output, fieldnames=list(rows[0]), delimiter="\t")
        writer.writeheader()
        writer.writerows(commands)

    summary = {
        "inputs": {
            "proto_4_8": str(args.proto48.resolve()),
            "proto_6_6_obfuscated": str(args.obf66.resolve()),
            "proto_6_6_deobfuscated": str(args.deobf66.resolve()),
            "translations": str(args.translations.resolve()),
        },
        "definition_counts": {
            "4_8_total": len(proto48),
            "4_8_commands": sum(item.cmdid is not None for item in proto48.values()),
            "6_6_obfuscated_total": len(obf66),
            "6_6_obfuscated_commands": sum(item.cmdid is not None for item in obf66.values()),
            "6_6_deobfuscated_total": len(deobf66),
            "name_translations": len(translations),
        },
        "mapping_counts": counters,
        "semantic_resolution_6_6": semantic_sources,
        "command_mapping_counts": {
            key: sum(row["status"] == key for row in commands) for key in counters
        },
        "notes": [
            "deep_unique is reciprocal-unique after six rounds of referenced-type structure",
            "shallow_unique is reciprocal-unique by field numbers/cardinality/type classes",
            "ambiguous rows are never auto-selected",
            "this report is evidence for review, not a generated protocol authority",
        ],
    }
    summary_path = args.output / "proto-structure-map-summary.json"
    summary_path.write_text(json.dumps(summary, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    if args.legacy48:
        if not args.legacy48.is_file():
            raise FileNotFoundError(f"Legacy 4.8 validation proto not found: {args.legacy48}")
        summary["legacy_validation"] = build_legacy_validation(
            args.legacy48, args.output, proto48, shallow48, deep48, rows
        )
        summary_path.write_text(
            json.dumps(summary, ensure_ascii=False, indent=2) + "\n", encoding="utf-8"
        )
    return summary


def main() -> None:
    root = Path(__file__).resolve().parents[1]
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--proto48", type=Path,
                        default=root / "protocols/client-4.8/Obfuscated.proto")
    parser.add_argument("--obf66", type=Path,
                        default=root / "protocols/genshin-protocol-master/6.6.0/Obfuscated.proto")
    parser.add_argument("--deobf66", type=Path,
                        default=root / "protocols/genshin-protocol-master/6.6.0/Deobfuscated.proto")
    parser.add_argument("--translations", type=Path,
                        default=root / "protocols/genshin-protocol-master/6.6.0/nameTranslation.txt")
    parser.add_argument("--output", type=Path,
                        default=root / "protocols/generated")
    parser.add_argument(
        "--legacy48", type=Path,
        default=root.parent / "LunaGC_4.8_work_old/gcproto_4.8/GC-Proto-4.8-gc-fix/deobf.proto",
        help="legacy same-version deobf used only as validation evidence",
    )
    args = parser.parse_args()
    summary = build_reports(args)
    print(json.dumps(summary, ensure_ascii=False, indent=2))


if __name__ == "__main__":
    main()
