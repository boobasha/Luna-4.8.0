#!/usr/bin/env python3
"""Print conservative structural evidence for the 4.8 social/signature chain."""

from __future__ import annotations

import importlib.util
import json
import sys
from pathlib import Path


def load_mapper(path: Path):
    spec = importlib.util.spec_from_file_location("proto_structure_map_social", path)
    module = importlib.util.module_from_spec(spec)
    sys.modules[spec.name] = module
    spec.loader.exec_module(module)
    return module


def render(definition) -> list[dict[str, object]]:
    return [
        {
            "number": field.number,
            "cardinality": field.cardinality,
            "type": field.type_name,
            "map_key": field.map_key,
        }
        for field in sorted(definition.fields, key=lambda item: item.number)
    ]


def main() -> None:
    root = Path(__file__).resolve().parents[1]
    mapper = load_mapper(root / "tools/proto-structure-map.py")
    paths = {
        "4.8": root / "protocols/client-4.8/Obfuscated.proto",
        "4.7": root / "protocols/reference-inputs/gc-proto-4.7/deobf.proto",
        "5.0": root / "protocols/reference-inputs/gc-proto-5.0/deobf.proto",
        "6.4": root / "protocols/genshin-protocol-master/6.4.0/Deobfuscated.proto",
        "6.5": root / "protocols/genshin-protocol-master/6.5.0/Deobfuscated.proto",
        "6.6": root / "protocols/genshin-protocol-master/6.6.0/Deobfuscated.proto",
    }
    protos = {version: mapper.parse_proto(path) for version, path in paths.items()}
    proto48 = protos["4.8"]
    report: dict[str, object] = {"known_versions": {}, "4.8_candidates": {}}

    targets = (
        "GetPlayerSocialDetailReq",
        "GetPlayerSocialDetailRsp",
        "SocialDetail",
        "SetPlayerSignatureReq",
        "SetPlayerSignatureRsp",
    )
    for version, definitions in protos.items():
        if version == "4.8":
            continue
        report["known_versions"][version] = {
            name: {
                "cmdid": definitions[name].cmdid,
                "fields": render(definitions[name]),
            }
            for name in targets if name in definitions
        }

    # Exact shallow candidates are useful for the stable 4.7/5.0 layouts. They
    # remain candidates until type-reference continuity is also established.
    for version in ("4.7", "5.0"):
        definitions = protos[version]
        for name in ("SocialDetail", "GetPlayerSocialDetailRsp", "SetPlayerSignatureRsp"):
            signature = mapper.shallow_signature(definitions[name], definitions)
            candidates = [
                candidate for candidate, definition in proto48.items()
                if mapper.shallow_signature(definition, proto48) == signature
            ]
            report["4.8_candidates"][f"same_shape_as_{version}_{name}"] = [
                {
                    "name": candidate,
                    "cmdid": proto48[candidate].cmdid,
                    "fields": render(proto48[candidate]),
                }
                for candidate in candidates
            ]

    # 4.8 SetPlayerSignatureReq is directly known by CmdId and raw field 10.
    req48 = proto48["BPCDALEJKIA"]
    report["4.8_known_set_signature_req"] = {
        "name": "BPCDALEJKIA",
        "cmdid": req48.cmdid,
        "fields": render(req48),
    }
    social48_candidates = report["4.8_candidates"]["same_shape_as_4.7_SocialDetail"]
    social48_names = {item["name"] for item in social48_candidates}
    report["4.8_social_wrappers"] = [
        {
            "name": name,
            "cmdid": definition.cmdid,
            "fields": render(definition),
        }
        for name, definition in proto48.items()
        if any(field.type_name in social48_names for field in definition.fields)
    ]
    report["4.8_two_field_string_int32_commands"] = [
        {
            "name": name,
            "cmdid": definition.cmdid,
            "fields": render(definition),
        }
        for name, definition in proto48.items()
        if definition.cmdid is not None
        and len(definition.fields) == 2
        and {field.type_name for field in definition.fields} == {"string", "int32"}
    ]
    print(json.dumps(report, ensure_ascii=False, indent=2))


if __name__ == "__main__":
    main()
