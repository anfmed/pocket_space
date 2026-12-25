#!/usr/bin/env python3
"""Patch ALEX5402/NewBlackbox native JNI code for Android 13+ ART compatibility.

Fixes the SIGABRT CheckJNI crash inside NativeCore.init(int) where Bcore calls
Field.getArtField()J without checking/clearing the resulting NoSuchMethodError
on Android 13+ ART. Also applies the same safe exception handling and field
fallback for Method/Executable.getArtMethod()J if present.
"""

from __future__ import annotations

import os
import re
import sys
from pathlib import Path
from typing import List, Optional, Tuple


CPP_EXTS = {".cpp", ".cc", ".cxx"}
HEADER_EXTS = {".h", ".hpp", ".hh"}
ALL_EXTS = CPP_EXTS | HEADER_EXTS | {".c"}

# Map missing reflection methods to ordered (field_name, field_sig, getter) fallbacks.
TARGET_METHODS = {
    "getArtField": [
        ("artField", "J", "GetLongField", "jlong"),
        ("artField", "I", "GetIntField", "jint"),
    ],
    "getArtMethod": [
        ("artMethod", "J", "GetLongField", "jlong"),
        ("artMethod", "I", "GetIntField", "jint"),
    ],
}

GENERIC_VAR_NAMES = {
    "mid",
    "m",
    "id",
    "method",
    "methodId",
    "method_id",
    "jmid",
    "fid",
    "fn",
}


def find_matching_paren(text: str, open_idx: int) -> int:
    """Return index of matching ')' for text[open_idx] == '(', or -1."""
    depth = 0
    i = open_idx
    n = len(text)
    while i < n:
        ch = text[i]
        if ch == '"':
            i += 1
            while i < n:
                if text[i] == "\\":
                    i += 2
                    continue
                if text[i] == '"':
                    break
                i += 1
        elif ch == "'":
            i += 1
            while i < n:
                if text[i] == "\\":
                    i += 2
                    continue
                if text[i] == "'":
                    break
                i += 1
        elif ch == "/" and i + 1 < n and text[i + 1] == "/":
            nl = text.find("\n", i + 2)
            i = n if nl == -1 else nl
            continue
        elif ch == "/" and i + 1 < n and text[i + 1] == "*":
            end = text.find("*/", i + 2)
            i = n if end == -1 else end + 1
        elif ch == "(":
            depth += 1
        elif ch == ")":
            depth -= 1
            if depth == 0:
                return i
        i += 1
    return -1


def split_top_level_args(arg_str: str) -> List[str]:
    """Split C/C++ argument string on top-level commas."""
    args: List[str] = []
    start = 0
    depth_paren = 0
    depth_angle = 0
    depth_bracket = 0
    depth_brace = 0
    i = 0
    n = len(arg_str)
    while i < n:
        ch = arg_str[i]
        if ch == '"':
            i += 1
            while i < n:
                if text_at(arg_str, i) == "\\":
                    i += 2
                    continue
                if arg_str[i] == '"':
                    break
                i += 1
        elif ch == "'":
            i += 1
            while i < n:
                if text_at(arg_str, i) == "\\":
                    i += 2
                    continue
                if arg_str[i] == "'":
                    break
                i += 1
        elif ch == "/" and i + 1 < n and arg_str[i + 1] == "/":
            nl = arg_str.find("\n", i + 2)
            i = n if nl == -1 else nl
            continue
        elif ch == "/" and i + 1 < n and arg_str[i + 1] == "*":
            end = arg_str.find("*/", i + 2)
            i = n if end == -1 else end + 1
        elif ch == "(":
            depth_paren += 1
        elif ch == ")":
            depth_paren = max(0, depth_paren - 1)
        elif ch == "[":
            depth_bracket += 1
        elif ch == "]":
            depth_bracket = max(0, depth_bracket - 1)
        elif ch == "{":
            depth_brace += 1
        elif ch == "}":
            depth_brace = max(0, depth_brace - 1)
        elif ch == "<":
            # Only treat '<' as template open when not likely a shift/compare inside parens
            depth_angle += 1
        elif ch == ">":
            if i > 0 and arg_str[i - 1] != "-":
                depth_angle = max(0, depth_angle - 1)
        elif ch == "," and depth_paren == 0 and depth_bracket == 0 and depth_brace == 0:
            args.append(arg_str[start:i].strip())
            start = i + 1
        i += 1
    tail = arg_str[start:].strip()
    if tail:
        args.append(tail)
    return args


def text_at(s: str, i: int) -> str:
    return s[i] if i < len(s) else ""


def is_in_comment_or_string(text: str, pos: int) -> bool:
    """Quick scan from line start to skip single-line // comments."""
    line_start = text.rfind("\n", 0, pos) + 1
    prefix = text[line_start:pos]
    return "//" in prefix


def normalize_expr(expr: str) -> str:
    return re.sub(r"\s+", "", expr.strip())


def build_safe_get_method_id(env_expr: str, cls_expr: str, name_lit: str, sig_lit: str) -> str:
    return (
        f"[&]() -> jmethodID {{ "
        f"jmethodID _ps_mid = {env_expr}->GetMethodID({cls_expr}, {name_lit}, {sig_lit}); "
        f"if ({env_expr}->ExceptionCheck()) {{ {env_expr}->ExceptionClear(); _ps_mid = nullptr; }} "
        f"return _ps_mid; }}()"
    )


def build_safe_call_long_method(
    env_expr: str,
    obj_expr: str,
    mid_expr: str,
    method_name: str,
) -> str:
    fallbacks = TARGET_METHODS[method_name]
    fb_lines: List[str] = []
    for idx, (field_name, field_sig, getter, jtype) in enumerate(fallbacks):
        fid_var = f"_ps_fid_{idx}"
        val_var = f"_ps_fval_{idx}"
        fb_lines.append(
            f'jfieldID {fid_var} = {env_expr}->GetFieldID(_ps_cls, "{field_name}", "{field_sig}"); '
            f"if ({env_expr}->ExceptionCheck()) {{ {env_expr}->ExceptionClear(); {fid_var} = nullptr; }} "
            f"if ({fid_var} != nullptr) {{ "
            f"{jtype} {val_var} = {env_expr}->{getter}(_ps_obj, {fid_var}); "
            f"{env_expr}->DeleteLocalRef(_ps_cls); "
            f"if (!{env_expr}->ExceptionCheck()) return static_cast<jlong>({val_var}); "
            f"{env_expr}->ExceptionClear(); "
            f"return 0; }}"
        )
    fallback_block = " ".join(fb_lines)
    return (
        f"[&]() -> jlong {{ "
        f"jobject _ps_obj = ({obj_expr}); "
        f"jmethodID _ps_mid = ({mid_expr}); "
        f"if (_ps_mid != nullptr && _ps_obj != nullptr) {{ "
        f"jlong _ps_val = {env_expr}->CallLongMethod(_ps_obj, _ps_mid); "
        f"if (!{env_expr}->ExceptionCheck()) return _ps_val; "
        f"{env_expr}->ExceptionClear(); }} "
        f"if (_ps_obj != nullptr) {{ "
        f"jclass _ps_cls = {env_expr}->GetObjectClass(_ps_obj); "
        f"if ({env_expr}->ExceptionCheck()) {{ {env_expr}->ExceptionClear(); _ps_cls = nullptr; }} "
        f"if (_ps_cls != nullptr) {{ "
        f"{fallback_block} "
        f"{env_expr}->DeleteLocalRef(_ps_cls); }} }} "
        f"return 0; }}()"
    )


def extract_assigned_lhs(text: str, expr_start: int) -> Optional[str]:
    """Extract LHS identifier/member expression if `... = GetMethodID(...)` precedes expr_start."""
    prefix = text[max(0, expr_start - 160) : expr_start]
    m = re.search(r"([A-Za-z_]\w*(?:\s*(?:->|\.)\s*[A-Za-z_]\w*)*)\s*=\s*$", prefix)
    if not m:
        return None
    lhs = m.group(1).strip()
    if lhs in {"return", "if", "else", "while", "for"}:
        return None
    return lhs


def print_context(path: Path, text: str, needle: str, radius: int = 18) -> None:
    lines = text.splitlines()
    hits = [i for i, line in enumerate(lines) if needle in line]
    if not hits:
        return
    print(f"--- Context for '{needle}' in {path} ---")
    shown = set()
    for idx in hits:
        start = max(0, idx - radius)
        end = min(len(lines), idx + radius + 1)
        if any(i in shown for i in range(start, end)):
            start = max(start, max(shown) + 1)
        if start >= end:
            continue
        for ln in range(start, end):
            shown.add(ln)
            marker = ">>>" if ln == idx else "   "
            print(f"{marker} {ln + 1:4d}: {lines[ln]}")
        print("    ...")


def find_target_method_from_expr(expr: str) -> Optional[str]:
    lowered = expr.lower()
    if "getartfield" in lowered or "get_art_field" in lowered:
        return "getArtField"
    if "getartmethod" in lowered or "get_art_method" in lowered:
        return "getArtMethod"
    return None


def scan_for_vars(files: List[Path]) -> Tuple[dict, dict]:
    """Pass 1: find variables/members assigned from GetMethodID(..., 'getArtField'/'getArtMethod', '()J')."""
    global_vars: dict = {}
    file_vars: dict = {}

    pattern = re.compile(r"\b([A-Za-z_]\w*)\s*->\s*GetMethodID\s*\(")
    for path in files:
        try:
            text = path.read_text(encoding="utf-8", errors="ignore")
        except OSError:
            continue
        for m in pattern.finditer(text):
            if is_in_comment_or_string(text, m.start()):
                continue
            open_idx = m.end() - 1
            close_idx = find_matching_paren(text, open_idx)
            if close_idx == -1:
                continue
            args = split_top_level_args(text[open_idx + 1 : close_idx])
            if len(args) != 3:
                continue
            name_clean = args[1].strip().strip('"')
            if name_clean not in TARGET_METHODS:
                continue
            lhs = extract_assigned_lhs(text, m.start())
            if not lhs:
                continue
            norm = normalize_expr(lhs)
            file_vars.setdefault(str(path), {})[norm] = name_clean
            if norm not in GENERIC_VAR_NAMES and ("." in norm or "->" in norm or "art" in norm.lower()):
                global_vars[norm] = name_clean
    return global_vars, file_vars


def patch_nested_call_long_with_get_method_id(text: str, path: Path) -> Tuple[str, int]:
    """Patch env->CallLongMethod(obj, env->GetMethodID(cls, 'getArtField', '()J'))."""
    pattern = re.compile(r"\b([A-Za-z_]\w*)\s*->\s*CallLongMethod\s*\(")
    out = []
    pos = 0
    count = 0
    for m in pattern.finditer(text):
        if m.start() < pos:
            continue
        if is_in_comment_or_string(text, m.start()):
            continue
        open_idx = m.end() - 1
        close_idx = find_matching_paren(text, open_idx)
        if close_idx == -1:
            continue
        # Skip already patched snippets
        if "_ps_mid" in text[open_idx : close_idx]:
            continue
        args = split_top_level_args(text[open_idx + 1 : close_idx])
        if len(args) != 2:
            continue
        nested = re.match(
            r"^\s*([A-Za-z_]\w*)\s*->\s*GetMethodID\s*\((.*)\)\s*$",
            args[1],
            re.DOTALL,
        )
        if not nested:
            continue
        g_args = split_top_level_args(nested.group(2))
        if len(g_args) != 3:
            continue
        name_clean = g_args[1].strip().strip('"')
        sig_clean = g_args[2].strip().strip('"')
        if name_clean not in TARGET_METHODS or sig_clean != "()J":
            continue

        env_expr = m.group(1)
        safe_mid = build_safe_get_method_id(nested.group(1), g_args[0], g_args[1], g_args[2])
        replacement = build_safe_call_long_method(env_expr, args[0], safe_mid, name_clean)
        out.append(text[pos : m.start()])
        out.append(replacement)
        pos = close_idx + 1
        count += 1
        print(f"PATCHED nested CallLongMethod({name_clean}) in {path}")
    out.append(text[pos:])
    return "".join(out), count


def patch_standalone_get_method_id(text: str, path: Path) -> Tuple[str, int]:
    """Patch env->GetMethodID(cls, 'getArtField', '()J') so pending exception is cleared."""
    pattern = re.compile(r"\b([A-Za-z_]\w*)\s*->\s*GetMethodID\s*\(")
    out = []
    pos = 0
    count = 0
    for m in pattern.finditer(text):
        if m.start() < pos:
            continue
        if is_in_comment_or_string(text, m.start()):
            continue
        # Skip if already inside our lambda wrapper
        lookback = text[max(0, m.start() - 48) : m.start()]
        if "jmethodID _ps_mid =" in lookback:
            continue
        open_idx = m.end() - 1
        close_idx = find_matching_paren(text, open_idx)
        if close_idx == -1:
            continue
        args = split_top_level_args(text[open_idx + 1 : close_idx])
        if len(args) != 3:
            continue
        name_clean = args[1].strip().strip('"')
        if name_clean not in TARGET_METHODS:
            continue
        env_expr = m.group(1)
        replacement = build_safe_get_method_id(env_expr, args[0], args[1], args[2])
        out.append(text[pos : m.start()])
        out.append(replacement)
        pos = close_idx + 1
        count += 1
        print(f"PATCHED GetMethodID({name_clean}) in {path}")
    out.append(text[pos:])
    return "".join(out), count


def patch_call_long_method(
    text: str,
    path: Path,
    local_vars: dict,
    global_vars: dict,
) -> Tuple[str, int]:
    """Patch env->CallLongMethod(obj, mid) when mid holds getArtField or getArtMethod."""
    pattern = re.compile(r"\b([A-Za-z_]\w*)\s*->\s*CallLongMethod\s*\(")
    out = []
    pos = 0
    count = 0
    for m in pattern.finditer(text):
        if m.start() < pos:
            continue
        if is_in_comment_or_string(text, m.start()):
            continue
        lookback = text[max(0, m.start() - 48) : m.start()]
        if "jlong _ps_val =" in lookback:
            continue
        open_idx = m.end() - 1
        close_idx = find_matching_paren(text, open_idx)
        if close_idx == -1:
            continue
        args = split_top_level_args(text[open_idx + 1 : close_idx])
        if len(args) != 2:
            continue
        mid_norm = normalize_expr(args[1])
        method_name = (
            local_vars.get(mid_norm)
            or global_vars.get(mid_norm)
            or find_target_method_from_expr(args[1])
        )
        if not method_name:
            continue
        env_expr = m.group(1)
        replacement = build_safe_call_long_method(env_expr, args[0], args[1], method_name)
        out.append(text[pos : m.start()])
        out.append(replacement)
        pos = close_idx + 1
        count += 1
        print(f"PATCHED CallLongMethod({args[1].strip()} -> {method_name}) in {path}")
    out.append(text[pos:])
    return "".join(out), count


JAVA_SAFE_FIELD_HELPERS = {
    "pastSigningCertificates": (
        "_psReadPastSigningCerts",
        """
    private static android.content.pm.Signature[] _psReadPastSigningCerts(Object details) {
        if (details == null) {
            return null;
        }
        try {
            java.lang.reflect.Field f = details.getClass().getField("pastSigningCertificates");
            Object val = f.get(details);
            if (val instanceof android.content.pm.Signature[]) {
                return (android.content.pm.Signature[]) val;
            }
        } catch (Throwable ignored) {
        }
        try {
            java.lang.reflect.Field f = details.getClass().getDeclaredField("pastSigningCertificates");
            f.setAccessible(true);
            Object val = f.get(details);
            if (val instanceof android.content.pm.Signature[]) {
                return (android.content.pm.Signature[]) val;
            }
        } catch (Throwable ignored) {
        }
        try {
            java.lang.reflect.Method m = details.getClass().getMethod("getPastSigningCertificates");
            Object val = m.invoke(details);
            if (val instanceof android.content.pm.Signature[]) {
                return (android.content.pm.Signature[]) val;
            }
        } catch (Throwable ignored) {
        }
        try {
            java.lang.reflect.Field f = details.getClass().getDeclaredField("mPastSigningCertificates");
            f.setAccessible(true);
            Object val = f.get(details);
            if (val instanceof android.content.pm.Signature[]) {
                return (android.content.pm.Signature[]) val;
            }
        } catch (Throwable ignored) {
        }
        return null;
    }
""",
    ),
    "baseCodePath": (
        "_psReadBaseCodePath",
        """
    private static String _psReadBaseCodePath(Object pkg) {
        if (pkg == null) {
            return null;
        }
        try {
            java.lang.reflect.Field f = pkg.getClass().getField("baseCodePath");
            Object val = f.get(pkg);
            if (val instanceof String) {
                return (String) val;
            }
        } catch (Throwable ignored) {
        }
        try {
            java.lang.reflect.Field f = pkg.getClass().getDeclaredField("baseCodePath");
            f.setAccessible(true);
            Object val = f.get(pkg);
            if (val instanceof String) {
                return (String) val;
            }
        } catch (Throwable ignored) {
        }
        try {
            java.lang.reflect.Method m = pkg.getClass().getMethod("getBaseCodePath");
            Object val = m.invoke(pkg);
            if (val instanceof String) {
                return (String) val;
            }
        } catch (Throwable ignored) {
        }
        return null;
    }
""",
    ),
}


def find_top_level_class_open_brace(text: str) -> int:
    """Return index of '{' opening the top-level Java class declaration, or -1."""
    # Ignore comments/strings while scanning for top-level class declaration
    i = 0
    n = len(text)
    brace_depth = 0
    while i < n:
        ch = text[i]
        if ch == '"':
            i += 1
            while i < n:
                if text[i] == "\\":
                    i += 2
                    continue
                if text[i] == '"':
                    break
                i += 1
        elif ch == "'":
            i += 1
            while i < n:
                if text[i] == "\\":
                    i += 2
                    continue
                if text[i] == "'":
                    break
                i += 1
        elif ch == "/" and i + 1 < n and text[i + 1] == "/":
            nl = text.find("\n", i + 2)
            i = n if nl == -1 else nl
            continue
        elif ch == "/" and i + 1 < n and text[i + 1] == "*":
            end = text.find("*/", i + 2)
            i = n if end == -1 else end + 1
        elif ch == "{":
            brace_depth += 1
        elif ch == "}":
            brace_depth = max(0, brace_depth - 1)
        elif brace_depth == 0 and text.startswith("class", i):
            before = text[i - 1] if i > 0 else " "
            after = text[i + 5] if i + 5 < n else " "
            if not (before.isalnum() or before == "_") and not (after.isalnum() or after == "_"):
                brace_idx = text.find("{", i + 5)
                return brace_idx
        i += 1
    return -1


def mask_java_comments_and_strings(text: str) -> str:
    """Return a same-length copy with comments and string/char literals replaced by spaces."""
    chars = list(text)
    i = 0
    n = len(chars)
    while i < n:
        ch = chars[i]
        if ch == '"':
            chars[i] = " "
            i += 1
            while i < n:
                if chars[i] == "\\":
                    chars[i] = " "
                    if i + 1 < n:
                        chars[i + 1] = " "
                    i += 2
                    continue
                end_quote = chars[i] == '"'
                chars[i] = " "
                i += 1
                if end_quote:
                    break
            continue
        if ch == "'":
            chars[i] = " "
            i += 1
            while i < n:
                if chars[i] == "\\":
                    chars[i] = " "
                    if i + 1 < n:
                        chars[i + 1] = " "
                    i += 2
                    continue
                end_quote = chars[i] == "'"
                chars[i] = " "
                i += 1
                if end_quote:
                    break
            continue
        if ch == "/" and i + 1 < n and chars[i + 1] == "/":
            while i < n and chars[i] != "\n":
                chars[i] = " "
                i += 1
            continue
        if ch == "/" and i + 1 < n and chars[i + 1] == "*":
            chars[i] = " "
            chars[i + 1] = " "
            i += 2
            while i < n:
                if chars[i] == "*" and i + 1 < n and chars[i + 1] == "/":
                    chars[i] = " "
                    chars[i + 1] = " "
                    i += 2
                    break
                if chars[i] != "\n":
                    chars[i] = " "
                i += 1
            continue
        i += 1
    return "".join(chars)


def patch_java_hidden_field_reads(text: str, path: Path, field_name: str) -> Tuple[str, int]:
    """Replace RHS reads of `<receiver>.<field_name>` with a safe reflection helper call."""
    helper_name, helper_code = JAVA_SAFE_FIELD_HELPERS[field_name]
    masked = mask_java_comments_and_strings(text)

    # Match dotted receiver chain ending with .<field_name>
    pattern = re.compile(
        rf"\b([A-Za-z_]\w*(?:\.[A-Za-z_]\w*)*)\.{re.escape(field_name)}\b"
    )
    replacements: List[Tuple[int, int, str]] = []
    for m in pattern.finditer(masked):
        receiver = m.group(1)
        if receiver in {"this", "super"}:
            continue
        # Skip package/import statements or already-wrapped helper calls
        line_start = text.rfind("\n", 0, m.start()) + 1
        line_prefix = masked[line_start : m.start()].lstrip()
        if line_prefix.startswith(("import ", "package ")):
            continue
        if f"{helper_name}(" in text[max(0, m.start() - len(helper_name) - 4) : m.start()]:
            continue
        # Skip if LHS of assignment (=, +=, etc.) or increment/decrement (++, --)
        after_match = masked[m.end() : m.end() + 8].lstrip()
        if after_match.startswith(("++", "--")):
            continue
        if re.match(r"^(?:[+\-*/%&|^]|<<|>>|>>>)?=(?!=)", after_match):
            continue
        # Skip if preceded by ++/-- or a dot/identifier
        if m.start() > 0 and (text[m.start() - 1] == "." or text[m.start() - 1].isalnum()):
            continue
        if line_prefix.endswith(("++", "--")):
            continue
        # Skip if this is inside our own injected helper method
        if f"private static" in text[max(0, m.start() - 600) : m.start()] and helper_name in text[max(0, m.start() - 600) : m.start()]:
            continue

        orig_receiver = text[m.start(1) : m.end(1)]
        replacements.append((m.start(), m.end(), f"{helper_name}({orig_receiver})"))

    if not replacements:
        return text, 0

    out = []
    pos = 0
    for start, end, repl in replacements:
        out.append(text[pos:start])
        out.append(repl)
        pos = end
    out.append(text[pos:])
    updated = "".join(out)

    # Inject helper method into the top-level class body if not already present
    if f"{helper_name}(" not in text:
        brace_idx = find_top_level_class_open_brace(updated)
        if brace_idx == -1:
            print(f"WARNING: Could not find top-level class body in {path} for {helper_name}; skipping file.")
            return text, 0
        updated = updated[: brace_idx + 1] + helper_code + updated[brace_idx + 1 :]

    print(f"PATCHED {len(replacements)} hidden field read(s) of '.{field_name}' in {path}")
    return updated, len(replacements)


def patch_java_hidden_fields(engine_dir: Path) -> int:
    """Safely patch direct hidden field reads in Bcore Java sources (Android 13+ compatible)."""
    java_root = engine_dir / "Bcore/src/main/java"
    if not java_root.exists():
        print(f"NOTICE: Java directory not found at {java_root}")
        return 0

    java_files = sorted(java_root.rglob("*.java"))
    total = 0
    for p in java_files:
        orig = p.read_text(encoding="utf-8", errors="ignore")
        if "pastSigningCertificates" not in orig and "baseCodePath" not in orig:
            continue

        for field_name in ("pastSigningCertificates", "baseCodePath"):
            if field_name in orig:
                print_context(p, orig, field_name, radius=14)

        updated = orig
        file_patches = 0
        for field_name in ("pastSigningCertificates", "baseCodePath"):
            # Patch pastSigningCertificates everywhere in Bcore Java;
            # patch baseCodePath specifically in BPackage.java (where PackageParser.Package is read)
            if field_name == "baseCodePath" and p.name != "BPackage.java":
                continue
            if field_name in updated:
                updated, count = patch_java_hidden_field_reads(updated, p, field_name)
                file_patches += count

        if file_patches > 0 and updated != orig:
            p.write_text(updated, encoding="utf-8")
            total += file_patches

    print(f"=== NewBlackbox Java hidden-field patch summary: {total} replacement(s) applied ===")
    return total


BRANDING_REPLACEMENTS = [
    ("BlackBox Core", "PocketSpace Core"),
    ("Blackbox Core", "PocketSpace Core"),
    ("Core services are running", "PocketSpace Core is running"),
    ("BlackBox is running", "PocketSpace is running"),
    ("BlackBox virtual", "PocketSpace virtual"),
]


def patch_branding_strings(engine_dir: Path) -> int:
    """Rename BlackBox Core foreground notification strings to PocketSpace Core."""
    roots = [
        engine_dir / "Bcore/src/main/java",
        engine_dir / "Bcore/src/main/res",
    ]
    total = 0
    for root in roots:
        if not root.exists():
            continue
        for p in sorted(root.rglob("*")):
            if not p.is_file() or p.suffix.lower() not in {".java", ".kt", ".xml"}:
                continue
            orig = p.read_text(encoding="utf-8", errors="ignore")
            updated = orig
            file_hits = 0
            for old, new in BRANDING_REPLACEMENTS:
                count = updated.count(old)
                if count > 0:
                    updated = updated.replace(old, new)
                    file_hits += count
            if file_hits > 0 and updated != orig:
                print_context(p, orig, "BlackBox Core", radius=4)
                p.write_text(updated, encoding="utf-8")
                print(f"PATCHED branding ({file_hits} replacement(s)) in {p}")
                total += file_hits
    print(f"=== NewBlackbox branding patch summary: {total} replacement(s) applied ===")
    return total


LAUNCHER_WATCHDOG_FIELDS = """
    private final android.os.Handler _psLaunchHandler = new android.os.Handler(android.os.Looper.getMainLooper());
    private final Runnable _psLaunchWatchdog = new Runnable() {
        @Override
        public void run() {
            if (!isFinishing() && !isDestroyed()) {
                android.util.Log.w("SplashScreen", "Watchdog timeout reached in LauncherActivity; finishing");
                android.widget.Toast.makeText(
                    LauncherActivity.this,
                    "App took too long to open. Please try again.",
                    android.widget.Toast.LENGTH_SHORT
                ).show();
                finish();
            }
        }
    };
"""


def inject_after_method_open_brace(text: str, method_pattern: str, snippet: str) -> Tuple[str, bool]:
    """Insert snippet immediately after the opening '{' of a matching method declaration."""
    m = re.search(method_pattern, text)
    if not m:
        return text, False
    brace_idx = text.find("{", m.start())
    if brace_idx == -1:
        return text, False
    # If the method begins with super.<method>(...), insert right after that statement so Java stays valid.
    after = text[brace_idx + 1 :]
    super_match = re.match(r"\s*(super\.\w+\([^;]*\);)", after)
    if super_match:
        insert_pos = brace_idx + 1 + super_match.end()
    else:
        insert_pos = brace_idx + 1
    updated = text[:insert_pos] + "\n" + snippet + "\n" + text[insert_pos:]
    return updated, True


def patch_launcher_watchdog(engine_dir: Path) -> int:
    """Prevent LauncherActivity from hanging forever on a stuck splash screen."""
    path = engine_dir / "Bcore/src/main/java/top/niunaijun/blackbox/app/LauncherActivity.java"
    if not path.exists():
        print(f"NOTICE: LauncherActivity.java not found at {path}")
        return 0
    orig = path.read_text(encoding="utf-8", errors="ignore")
    print_context(path, orig, "onCreate", radius=14)
    print_context(path, orig, "launchAppAsync", radius=24)

    if "_psLaunchWatchdog" in orig:
        print(f"SKIP: LauncherActivity watchdog already applied in {path}")
        return 0

    brace_idx = find_top_level_class_open_brace(orig)
    if brace_idx == -1:
        print(f"WARNING: Could not find class brace in {path}; skipping watchdog patch.")
        return 0

    updated = orig[: brace_idx + 1] + LAUNCHER_WATCHDOG_FIELDS + orig[brace_idx + 1 :]

    # Schedule 10s watchdog in onCreate()
    updated, ok_create = inject_after_method_open_brace(
        updated,
        r"\b(?:protected|public)\s+void\s+onCreate\s*\([^)]*\)",
        "        _psLaunchHandler.removeCallbacks(_psLaunchWatchdog);\n"
        "        _psLaunchHandler.postDelayed(_psLaunchWatchdog, 10000L);",
    )
    if not ok_create:
        print(f"WARNING: Could not locate onCreate() in {path}; skipping watchdog patch.")
        return 0

    # Cancel watchdog in onPause()
    cancel_stmt = "        _psLaunchHandler.removeCallbacks(_psLaunchWatchdog);"
    if re.search(r"\b(?:protected|public)\s+void\s+onPause\s*\(\s*\)", updated):
        updated, _ = inject_after_method_open_brace(
            updated,
            r"\b(?:protected|public)\s+void\s+onPause\s*\(\s*\)",
            cancel_stmt,
        )
    else:
        close_idx = updated.rfind("}")
        if close_idx != -1:
            updated = (
                updated[:close_idx]
                + "\n    @Override\n    protected void onPause() {\n"
                + "        _psLaunchHandler.removeCallbacks(_psLaunchWatchdog);\n"
                + "        super.onPause();\n    }\n"
                + updated[close_idx:]
            )

    # Cancel watchdog in onDestroy()
    if re.search(r"\b(?:protected|public)\s+void\s+onDestroy\s*\(\s*\)", updated):
        updated, _ = inject_after_method_open_brace(
            updated,
            r"\b(?:protected|public)\s+void\s+onDestroy\s*\(\s*\)",
            cancel_stmt,
        )
    else:
        close_idx = updated.rfind("}")
        if close_idx != -1:
            updated = (
                updated[:close_idx]
                + "\n    @Override\n    protected void onDestroy() {\n"
                + "        _psLaunchHandler.removeCallbacks(_psLaunchWatchdog);\n"
                + "        super.onDestroy();\n    }\n"
                + updated[close_idx:]
            )

    path.write_text(updated, encoding="utf-8")
    print(f"PATCHED LauncherActivity 10s watchdog in {path}")
    return 1


def patch_bprocess_manager_null_bundle(engine_dir: Path) -> int:
    """Prevent NullPointerException in BProcessManagerService.initAppProcessL when ProviderCall returns null."""
    path = engine_dir / "Bcore/src/main/java/top/niunaijun/blackbox/core/system/BProcessManagerService.java"
    if not path.exists():
        print(f"NOTICE: BProcessManagerService.java not found at {path}")
        return 0
    orig = path.read_text(encoding="utf-8", errors="ignore")
    print_context(path, orig, "initAppProcessL", radius=26)

    if "_psNullBundleGuard" in orig:
        print(f"SKIP: BProcessManagerService null-bundle guard already applied in {path}")
        return 0

    m_method = re.search(
        r"\b(private|public|protected)?\s*(boolean|void)\s+initAppProcessL\s*\([^)]*\)\s*\{",
        orig,
    )
    if not m_method:
        print(f"NOTICE: Could not match initAppProcessL signature in {path}; skipping null-bundle patch.")
        return 0

    ret_type = m_method.group(2)
    ret_stmt = "return false;" if ret_type == "boolean" else "return;"
    search_start = m_method.end()
    search_window = orig[search_start : search_start + 1800]

    # Match `[final] Bundle <var> = ProviderCall.callSafely(...);`
    m_call = re.search(
        r"([ \t]*)(?:final\s+)?Bundle\s+([A-Za-z_]\w*)\s*=\s*(ProviderCall\.callSafely\s*\([^;]*\))\s*;",
        search_window,
        re.DOTALL,
    )
    if not m_call:
        print(f"NOTICE: Could not match ProviderCall.callSafely(...) assignment inside initAppProcessL; skipping.")
        return 0

    indent = m_call.group(1)
    var_name = m_call.group(2)
    call_expr = m_call.group(3)
    # Strip any trailing `final ` safely by storing retry in a non-final local variable
    raw_stmt = m_call.group(0)
    non_final_stmt = re.sub(r"\bfinal\s+", "", raw_stmt, count=1)
    guard = (
        f"{non_final_stmt}"
        f"\n{indent}// _psNullBundleGuard: retry once & avoid NPE leaving zombie ProcessRecord\n"
        f"{indent}if ({var_name} == null) {{\n"
        f"{indent}    try {{ Thread.sleep(250L); }} catch (InterruptedException ignored) {{}}\n"
        f"{indent}    {var_name} = {call_expr};\n"
        f"{indent}}}\n"
        f"{indent}if ({var_name} == null) {{\n"
        f'{indent}    android.util.Log.e("BProcessManager", "ProviderCall returned null in initAppProcessL");\n'
        f"{indent}    {ret_stmt}\n"
        f"{indent}}}\n"
    )
    abs_start = search_start + m_call.start()
    abs_end = search_start + m_call.end()
    updated = orig[:abs_start] + guard + orig[abs_end:]
    path.write_text(updated, encoding="utf-8")
    print(f"PATCHED BProcessManagerService.initAppProcessL null-bundle guard in {path}")
    return 1


def patch_package_installer_proxy(engine_dir: Path) -> int:
    """Fix Aurora Store crash: SecurityException in IPackageInstaller.getMySessions() under host UID."""
    path = engine_dir / "Bcore/src/main/java/top/niunaijun/blackbox/fake/service/IPackageManagerProxy.java"
    if not path.exists():
        print(f"NOTICE: IPackageManagerProxy.java not found at {path}")
        return 0
    orig = path.read_text(encoding="utf-8", errors="ignore")
    if "getPackageInstaller" in orig:
        print_context(path, orig, "getPackageInstaller", radius=16)
        print(f"NOTICE: IPackageManagerProxy.java already mentions getPackageInstaller; skipping injection.")
        return 0
    if "_PsGetPackageInstaller" in orig:
        print(f"SKIP: _PsGetPackageInstaller already applied in {path}")
        return 0

    if "@ProxyMethod" not in orig or "extends MethodHook" not in orig:
        print(f"NOTICE: Unexpected MethodHook pattern in {path}; skipping getPackageInstaller patch.")
        return 0

    # Match hook visibility from existing MethodHook subclasses in the same file
    m_sig = re.search(
        r"\b(public|protected)\s+Object\s+hook\s*\(\s*Object\s+\w+\s*,\s*Method\s+\w+\s*,\s*Object\[\]\s+\w+\s*\)",
        orig,
    )
    vis = m_sig.group(1) if m_sig else "protected"

    # Match host pkg helper present in BlackBoxCore
    core_path = engine_dir / "Bcore/src/main/java/top/niunaijun/blackbox/BlackBoxCore.java"
    core_text = core_path.read_text(encoding="utf-8", errors="ignore") if core_path.exists() else ""
    if "getHostPkg()" in core_text:
        host_pkg_expr = "top.niunaijun.blackbox.BlackBoxCore.getHostPkg()"
    else:
        host_pkg_expr = "top.niunaijun.blackbox.BlackBoxCore.getContext().getPackageName()"

    hook_code = f"""
    @ProxyMethod("getPackageInstaller")
    public static class _PsGetPackageInstaller extends MethodHook {{
        @Override
        {vis} Object hook(Object who, java.lang.reflect.Method method, Object[] args) throws Throwable {{
            Object raw = method.invoke(who, args);
            if (raw == null) {{
                return null;
            }}
            try {{
                final Class<?> iface = Class.forName("android.content.pm.IPackageInstaller");
                if (!iface.isInstance(raw)) {{
                    return raw;
                }}
                final Object target = raw;
                return java.lang.reflect.Proxy.newProxyInstance(
                    iface.getClassLoader(),
                    new Class<?>[]{{ iface }},
                    new java.lang.reflect.InvocationHandler() {{
                        @Override
                        public Object invoke(Object proxy, java.lang.reflect.Method m, Object[] mArgs) throws Throwable {{
                            String name = m.getName();
                            if (mArgs != null && mArgs.length > 0 && (
                                "getMySessions".equals(name) ||
                                "createSession".equals(name) ||
                                "updateSessionAppIcon".equals(name) ||
                                "updateSessionAppLabel".equals(name) ||
                                "abandonSession".equals(name) ||
                                "openSession".equals(name) ||
                                "getSessionInfo".equals(name) ||
                                "uninstall".equals(name) ||
                                "installExistingPackage".equals(name)
                            )) {{
                                String hostPkg = null;
                                String appPkg = null;
                                try {{
                                    hostPkg = {host_pkg_expr};
                                    appPkg = top.niunaijun.blackbox.app.BActivityThread.getAppPackageName();
                                }} catch (Throwable ignored) {{
                                }}
                                if (hostPkg != null && !hostPkg.isEmpty()) {{
                                    for (int i = 0; i < mArgs.length; i++) {{
                                        if (mArgs[i] instanceof String && appPkg != null && appPkg.equals(mArgs[i])) {{
                                            mArgs[i] = hostPkg;
                                        }}
                                    }}
                                }}
                            }}
                            try {{
                                return m.invoke(target, mArgs);
                            }} catch (java.lang.reflect.InvocationTargetException ite) {{
                                Throwable cause = ite.getCause() != null ? ite.getCause() : ite;
                                if (cause instanceof SecurityException) {{
                                    if ("getMySessions".equals(name) || "getAllSessions".equals(name) || "getStagedSessions".equals(name)) {{
                                        try {{
                                            Class<?> sliceCls = Class.forName("android.content.pm.ParceledListSlice");
                                            java.lang.reflect.Method emptyM = sliceCls.getMethod("emptyList");
                                            return emptyM.invoke(null);
                                        }} catch (Throwable ignored) {{
                                            try {{
                                                Class<?> sliceCls = Class.forName("android.content.pm.ParceledListSlice");
                                                return sliceCls.getConstructor(java.util.List.class).newInstance(new java.util.ArrayList<>());
                                            }} catch (Throwable ignored2) {{
                                                return null;
                                            }}
                                        }}
                                    }}
                                    if ("getSessionInfo".equals(name) || m.getReturnType() == Void.TYPE) {{
                                        return null;
                                    }}
                                }}
                                throw cause;
                            }}
                        }}
                    }}
                );
            }} catch (Throwable ignored) {{
                return raw;
            }}
        }}
    }}
"""
    close_idx = orig.rfind("}")
    if close_idx == -1:
        return 0
    updated = orig[:close_idx] + hook_code + "\n" + orig[close_idx:]
    path.write_text(updated, encoding="utf-8")
    print(f"PATCHED IPackageManagerProxy with _PsGetPackageInstaller in {path}")
    return 1


def log_diagnostic_sources(engine_dir: Path) -> None:
    """Print key BlackBoxCore/NativeCore/BPackageManagerService snippets for CI visibility."""
    java_candidates = [
        (engine_dir / "Bcore/src/main/java/top/niunaijun/blackbox/BlackBoxCore.java", ["ensureProperInitialization", "Reflection.unseal"]),
        (engine_dir / "Bcore/src/main/java/top/niunaijun/blackbox/core/NativeCore.java", ["disableHiddenApi"]),
        (engine_dir / "Bcore/src/main/java/top/niunaijun/blackbox/core/system/pm/BPackageManagerService.java", ["installPackageAsUserLocked", "install finish:"]),
        (engine_dir / "Bcore/src/main/java/top/niunaijun/blackbox/fake/frameworks/BActivityManager.java", ["Failed to start activity after 3 retries"]),
    ]
    for p, needles in java_candidates:
        if not p.exists():
            continue
        text = p.read_text(encoding="utf-8", errors="ignore")
        for needle in needles:
            if needle in text:
                print_context(p, text, needle, radius=16)


def patch_file_c_style_notice(text: str, path: Path) -> None:
    if path.suffix.lower() == ".c" and any(k in text for k in TARGET_METHODS):
        print(f"WARNING: Found target method in plain C file {path}; please inspect context above.")


def main() -> int:
    engine_dir = Path(sys.argv[1] if len(sys.argv) > 1 else "engine/NewBlackbox")
    if not engine_dir.exists():
        print(f"Engine directory not found: {engine_dir}", file=sys.stderr)
        return 1

    log_diagnostic_sources(engine_dir)
    patch_branding_strings(engine_dir)
    patch_java_hidden_fields(engine_dir)
    patch_launcher_watchdog(engine_dir)
    patch_bprocess_manager_null_bundle(engine_dir)
    patch_package_installer_proxy(engine_dir)

    cpp_root = engine_dir / "Bcore/src/main/cpp"
    if not cpp_root.exists():
        print(f"NOTICE: C++ directory not found at {cpp_root}")
        return 0

    files = sorted(
        p for p in cpp_root.rglob("*") if p.is_file() and p.suffix.lower() in ALL_EXTS
    )
    print(f"Scanning {len(files)} native source files under {cpp_root} ...")

    # Print context for every occurrence of target methods and NativeCore init
    for p in files:
        text = p.read_text(encoding="utf-8", errors="ignore")
        for key in TARGET_METHODS:
            if key in text:
                print_context(p, text, key, radius=20)
        if "NativeCore" in text and "init" in text and ("JniHook" in text or "InitJniHook" in text):
            print_context(p, text, "InitJniHook", radius=15)

    global_vars, file_vars = scan_for_vars(files)
    if global_vars or file_vars:
        print(f"Detected target jmethodID variables: global={global_vars}, local_files={list(file_vars.keys())}")

    total_patches = 0
    for p in files:
        if p.suffix.lower() not in CPP_EXTS and p.suffix.lower() not in HEADER_EXTS:
            text = p.read_text(encoding="utf-8", errors="ignore")
            patch_file_c_style_notice(text, p)
            continue

        orig = p.read_text(encoding="utf-8", errors="ignore")
        local_map = file_vars.get(str(p), {})

        has_candidate = (
            any(k in orig for k in TARGET_METHODS)
            or any(k in orig for k in local_map)
            or any(k in orig for k in global_vars)
            or "get_art_field" in orig.lower()
            or "get_art_method" in orig.lower()
        )
        if not has_candidate:
            continue

        updated = orig
        updated, c1 = patch_nested_call_long_with_get_method_id(updated, p)
        updated, c2 = patch_standalone_get_method_id(updated, p)
        updated, c3 = patch_call_long_method(updated, p, local_map, global_vars)
        file_patches = c1 + c2 + c3

        if file_patches > 0 and updated != orig:
            p.write_text(updated, encoding="utf-8")
            total_patches += file_patches

    print(f"=== NewBlackbox JNI patch summary: {total_patches} replacement(s) applied ===")
    if total_patches == 0:
        print("WARNING: No getArtField/getArtMethod JNI call sites were patched! Check logs above.")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
