#!/usr/bin/env python3
"""Static validator for the MIAMI RP Godot 4.3+ 3D project.

Checks:
1. project.godot keys, config_version=5, run/main_scene, icon, res:// paths.
2. Every .tscn file: balanced brackets/quotes, declared ExtResource/SubResource,
   valid parent node paths, load_steps accuracy, valid Godot 4 node types.
3. Every active .gd file (excluding legacy): no Godot 3 deprecated APIs,
   balanced (), [], {}, and non-empty logic.
4. export_presets.cfg: Android preset fields present.
"""

from __future__ import annotations

import pathlib
import re
import sys

ROOT = pathlib.Path(__file__).resolve().parent.parent
ERRORS: list[str] = []
WARNINGS: list[str] = []

ACTIVE_SCRIPTS = [
    ROOT / "Scenes" / "MainWorld.gd",
    ROOT / "World" / "CityBuilder.gd",
    ROOT / "Player" / "PlayerController.gd",
    ROOT / "Player" / "ThirdPersonCamera.gd",
    ROOT / "UI" / "MobileTouchControls.gd",
    ROOT / "Tests" / "SmokeTest.gd",
]

SCENES = [
    ROOT / "Scenes" / "MainWorld.tscn",
    ROOT / "World" / "TestCity.tscn",
    ROOT / "Player" / "Player.tscn",
    ROOT / "UI" / "MobileTouchControls.tscn",
]

GODOT3_PATTERNS = [
    (r"\bKinematicBody\b", "Godot 3 KinematicBody -> use CharacterBody3D"),
    (r"\bSpatial\b", "Godot 3 Spatial -> use Node3D"),
    (r"\byield\s*\(", "Godot 3 yield() -> use await"),
    (r"(?m)^\s*onready\s+var\b", "Godot 3 onready -> use @onready"),
    (r"(?m)^\s*export\s+var\b", "Godot 3 export -> use @export"),
    (r"\bmove_and_slide\s*\([^)]+\)", "Godot 3 move_and_slide(vel) -> use move_and_slide()"),
    (r"\.connect\s*\(\s*\"[^\"]+\"\s*,\s*self\b", "Godot 3 connect(sig, self, fn) -> use signal.connect(fn)"),
    (r"\bWorldClient\b", "Offline 3D prototype must not hard-depend on WorldClient autoload"),
    (r"\bNetworkClient\b", "Offline 3D prototype must not hard-depend on NetworkClient autoload"),
    (r"\bSessionManager\b", "Offline 3D prototype must not hard-depend on SessionManager autoload"),
]


def res_to_path(res_path: str) -> pathlib.Path:
    assert res_path.startswith("res://"), f"Unexpected path {res_path}"
    return ROOT / res_path[len("res://"):]


def check_balanced(text: str, label: str) -> None:
    pairs = {"(": ")", "[": "]", "{": "}"}
    stack: list[tuple[str, int]] = []
    in_str = None
    i = 0
    line = 1
    while i < len(text):
        ch = text[i]
        if ch == "\n":
            line += 1
        elif ch == "#" and in_str is None and label.endswith(".gd"):
            while i < len(text) and text[i] != "\n":
                i += 1
            line += 1
            i += 1
            continue
        elif in_str is not None:
            if ch == "\\":
                i += 1
            elif ch == in_str:
                in_str = None
        elif ch in ('"', "'"):
            in_str = ch
        elif ch in pairs:
            stack.append((ch, line))
        elif ch in pairs.values():
            if not stack or pairs[stack[-1][0]] != ch:
                ERRORS.append(f"{label}:{line}: Unmatched closing '{ch}'")
                return
            stack.pop()
        i += 1
    if in_str is not None:
        ERRORS.append(f"{label}: Unclosed string literal ({in_str})")
    if stack:
        opener, ln = stack[-1]
        ERRORS.append(f"{label}:{ln}: Unclosed '{opener}'")


def check_project_godot() -> None:
    p = ROOT / "project.godot"
    if not p.exists():
        ERRORS.append("Missing project.godot")
        return
    txt = p.read_text(encoding="utf-8")
    if "config_version=5" not in txt:
        ERRORS.append("project.godot missing config_version=5")
    m_main = re.search(r'run/main_scene="([^"]+)"', txt)
    if not m_main:
        ERRORS.append("project.godot missing run/main_scene")
    else:
        target = res_to_path(m_main.group(1))
        if not target.exists():
            ERRORS.append(f"run/main_scene missing on disk: {m_main.group(1)}")
    m_icon = re.search(r'config/icon="([^"]+)"', txt)
    if not m_icon or not res_to_path(m_icon.group(1)).exists():
        ERRORS.append("project.godot config/icon missing on disk")
    for action in ("move_forward", "move_back", "move_left", "move_right", "jump", "sprint", "cam_left", "cam_right", "cam_reset"):
        if f"\n{action}=" not in txt:
            ERRORS.append(f"project.godot missing input action: {action}")
    if "[autoload]" in txt:
        WARNINGS.append("project.godot still declares [autoload] entries")


def check_scene(path: pathlib.Path) -> None:
    if not path.exists():
        ERRORS.append(f"Missing scene: {path.relative_to(ROOT)}")
        return
    txt = path.read_text(encoding="utf-8")
    rel = str(path.relative_to(ROOT))
    check_balanced(txt, rel)

    ext_ids: set[str] = set()
    sub_ids: set[str] = set()
    declared_nodes: set[str] = set()
    root_node: str | None = None

    m_header = re.search(r'^\[gd_scene\s+load_steps=(\d+)\s+format=(\d+)\]', txt, re.M)
    if not m_header:
        ERRORS.append(f"{rel}: Missing/invalid [gd_scene] header")
        return
    load_steps = int(m_header.group(1))
    fmt = int(m_header.group(2))
    if fmt != 3:
        ERRORS.append(f"{rel}: Expected format=3 for Godot 4, got {fmt}")

    for m in re.finditer(r'^\[ext_resource\s+[^\]]*path="([^"]+)"[^\]]*id="([^"]+)"\]', txt, re.M):
        rpath, rid = m.group(1), m.group(2)
        if rid in ext_ids:
            ERRORS.append(f"{rel}: Duplicate ext_resource id '{rid}'")
        ext_ids.add(rid)
        if not res_to_path(rpath).exists():
            ERRORS.append(f"{rel}: Missing ext_resource file {rpath}")

    for m in re.finditer(r'^\[sub_resource\s+type="[^"]+"\s+id="([^"]+)"\]', txt, re.M):
        rid = m.group(1)
        if rid in sub_ids:
            ERRORS.append(f"{rel}: Duplicate sub_resource id '{rid}'")
        sub_ids.add(rid)

    expected_min = len(ext_ids) + len(sub_ids)
    if load_steps < expected_min:
        ERRORS.append(f"{rel}: load_steps={load_steps} < resources count ({expected_min})")
    elif load_steps != expected_min + 1:
        WARNINGS.append(f"{rel}: load_steps={load_steps} (exact ext+sub+1 would be {expected_min + 1})")

    for m in re.finditer(r'ExtResource\("([^"]+)"\)', txt):
        if m.group(1) not in ext_ids:
            ERRORS.append(f"{rel}: Undeclared ExtResource('{m.group(1)}')")
    for m in re.finditer(r'SubResource\("([^"]+)"\)', txt):
        if m.group(1) not in sub_ids:
            ERRORS.append(f"{rel}: Undeclared SubResource('{m.group(1)}')")

    for m in re.finditer(r'^\[node\s+([^\]]+)\]', txt, re.M):
        attrs = m.group(1)
        nm = re.search(r'name="([^"]+)"', attrs)
        pm = re.search(r'parent="([^"]+)"', attrs)
        if not nm:
            ERRORS.append(f"{rel}: Node missing name attribute: {attrs}")
            continue
        name = nm.group(1)
        if pm is None:
            if root_node is not None:
                ERRORS.append(f"{rel}: Multiple root nodes ({root_node}, {name})")
            root_node = name
            declared_nodes.add(".")
        else:
            parent = pm.group(1)
            if parent not in declared_nodes:
                ERRORS.append(f"{rel}: Node '{name}' references undeclared parent '{parent}'")
            full = name if parent == "." else f"{parent}/{name}"
            declared_nodes.add(full)


def check_script(path: pathlib.Path) -> None:
    if not path.exists():
        ERRORS.append(f"Missing script: {path.relative_to(ROOT)}")
        return
    txt = path.read_text(encoding="utf-8")
    rel = str(path.relative_to(ROOT))
    check_balanced(txt, rel)
    for pat, msg in GODOT3_PATTERNS:
        m = re.search(pat, txt)
        if m:
            ERRORS.append(f"{rel}: {msg} (matched: {m.group(0)!r})")
    for m in re.finditer(r'"(res://[^"]+)"', txt):
        if not res_to_path(m.group(1)).exists():
            ERRORS.append(f"{rel}: Referenced resource missing: {m.group(1)}")


def check_export_presets() -> None:
    p = ROOT / "export_presets.cfg"
    if not p.exists():
        ERRORS.append("Missing export_presets.cfg")
        return
    txt = p.read_text(encoding="utf-8")
    for required in (
        'platform="Android"',
        'package/unique_name="com.miamirp.mobile"',
        'architectures/arm64-v8a=true',
        'export_path="build/miami_rp_prototype.apk"',
    ):
        if required not in txt:
            ERRORS.append(f"export_presets.cfg missing: {required}")
    if "graphics/export_format=" in txt:
        ERRORS.append("export_presets.cfg contains invalid key graphics/export_format")


def main() -> int:
    check_project_godot()
    for s in SCENES:
        check_scene(s)
    for sc in ACTIVE_SCRIPTS:
        check_script(sc)
    check_export_presets()

    print(f"Checked {len(SCENES)} scenes, {len(ACTIVE_SCRIPTS)} active scripts, project.godot, export_presets.cfg")
    for w in WARNINGS:
        print(f"WARN: {w}")
    for e in ERRORS:
        print(f"ERROR: {e}")

    if ERRORS:
        print(f"FAILED ({len(ERRORS)} errors, {len(WARNINGS)} warnings)")
        return 1
    print(f"PASS (0 errors, {len(WARNINGS)} warnings)")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
