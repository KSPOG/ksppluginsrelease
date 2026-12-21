#!/usr/bin/env python3
"""Audit production plugin descriptors and generate the pinned Source Loader compile shim."""
import argparse
from pathlib import Path
import re
import sys

ROOT = Path(__file__).resolve().parents[1]
# From the actual KSP Source Loader 2.3.3 compileUnit bytecode:
# it generates this class when the Microbot JAR does not provide PluginConstants.
CONSTANTS = """package net.runelite.client.plugins.microbot;
public final class PluginConstants {
 private PluginConstants(){}
 public static final String DEFAULT_PREFIX="<html>[<font color=#b8f704>MB</font>] ";
 public static final String KSP="<html>[<font color=#b8f704>KSP</font>] ";
 public static final boolean DEFAULT_ENABLED=false, IS_EXTERNAL=true;
}
"""
FIELDS = ("name", "description", "tags", "version", "minClientVersion",
          "enabledByDefault", "isExternal")
ENABLED_EXCEPTIONS = {
    "kspaccountbuilder/KspAccountBuilderPlugin.java",
    "kspsupport/KspSupportPlugin.java",
}
NAME_EXCEPTIONS = {
    "mining/AutoMiningPlugin.java",  # retain its existing Mocrosoft attribution
    "kspsupport/KspSupportPlugin.java",  # stable hidden support service name
}
CLASS = re.compile(r"^\s*(?:(?:public|protected|private|abstract|final|static)\s+)*"
                   r"class\s+(\w+)\s+extends\s+(?:net\.runelite\.client\.plugins\.)?Plugin\b", re.M)
COMMENTS = re.compile(r'"(?:\\.|[^"\\])*"|\'(?:\\.|[^\'\\])*\'|//[^\n]*|/\*[\s\S]*?\*/')
SKIP = {"tests", "test", "fixtures", "tools", "build", "target", "dist", "node_modules"}


def write_plugin_constants(root):
    path = Path(root) / "net/runelite/client/plugins/microbot/PluginConstants.java"
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(CONSTANTS, encoding="utf-8")
    return path


def without_comments(source):
    return COMMENTS.sub(lambda match: match.group(0) if match.group(0)[0] in ('"', "'")
                        else "\n" * match.group(0).count("\n"), source)


def annotation_fields(source):
    match = re.search(r"@(?:net\.runelite\.client\.plugins\.)?PluginDescriptor\s*\(", source)
    if not match:
        raise ValueError("missing @PluginDescriptor")
    body = source[match.end():]
    depth, quote, escape, start = 0, False, False, 0
    values = {}
    for i, char in enumerate(body):
        if quote:
            if escape:
                escape = False
            elif char == "\\":
                escape = True
            elif char == '"':
                quote = False
            continue
        if char == '"':
            quote = True
        elif char in "({[":
            depth += 1
        elif char in ")}]":
            if depth:
                depth -= 1
                continue
            if char != ")":
                raise ValueError("unbalanced descriptor")
            add_field(values, body[start:i])
            return values
        elif char == "," and depth == 0:
            add_field(values, body[start:i])
            start = i + 1
    raise ValueError("unclosed descriptor")


def add_field(values, fragment):
    if not fragment.strip():
        return
    key, sep, value = fragment.strip().partition("=")
    key, value = key.strip(), value.strip()
    if not sep or not key or not value or key in values:
        raise ValueError("malformed or duplicate descriptor field: " + fragment.strip())
    values[key] = value


def audit(root):
    errors, count = [], 0
    for path in sorted(root.rglob("*.java")):
        relative = path.relative_to(root)
        if any(part in SKIP or part.startswith(".") for part in relative.parts[:-1]):
            continue
        source = without_comments(path.read_text(encoding="utf-8"))
        previous_end = 0
        for match in CLASS.finditer(source):
            count += 1
            label = relative.as_posix()
            try:
                fields = annotation_fields(source[previous_end:match.start()])
                for field in FIELDS:
                    if field not in fields:
                        raise ValueError("missing explicit " + field)
                if fields["isExternal"] != "PluginConstants.IS_EXTERNAL":
                    raise ValueError("use PluginConstants.IS_EXTERNAL")
                if fields["enabledByDefault"] != "PluginConstants.DEFAULT_ENABLED":
                    if label not in ENABLED_EXCEPTIONS or fields["enabledByDefault"] != "true":
                        raise ValueError("use PluginConstants.DEFAULT_ENABLED")
                if label not in NAME_EXCEPTIONS and not re.fullmatch(
                        r'PluginConstants\.KSP\s*\+\s*"[^"]+"', fields["name"]):
                    raise ValueError("use PluginConstants.KSP + plugin name")
                if "import net.runelite.client.plugins.microbot.PluginConstants;" not in source:
                    raise ValueError("missing PluginConstants import")
            except ValueError as error:
                errors.append(f"{label}: {error}")
            previous_end = match.end()
    if not count:
        errors.append("No production plugin classes found")
    return count, errors


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--root", type=Path, default=ROOT)
    parser.add_argument("--constants-dir", type=Path)
    args = parser.parse_args()
    count, errors = audit(args.root.resolve())
    if errors:
        print("\n".join(errors), file=sys.stderr)
        return 1
    if args.constants_dir:
        write_plugin_constants(args.constants_dir)
    print(f"PASS: {count} production plugin descriptors")
    return 0


if __name__ == "__main__":
    sys.exit(main())
