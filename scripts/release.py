#!/usr/bin/env python3
"""Releases only the plugins that changed.

Every plugin's schema has the version of its last release, as the default of its `version`. That default decides
which plugins a release publishes: those whose default equals the release's version. The Git tag decides the version.

  scripts/release.py prepare 0.11.0   before tagging: sets the default (and the docs) of the plugins that changed
  scripts/release.py list 0.11.0      in the release workflow: the plugins to publish
"""

from __future__ import annotations

import argparse
import io
import json
import re
import subprocess
import sys
import tarfile
import tempfile
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
VERSION = re.compile(r"\d+\.\d+\.\d+(-[0-9A-Za-z.-]+)?")
# Only the plugin class's own version: a schema can have others, e.g. the OpenAPI4s version in Openapi4sPlugin.pkl
PLUGIN_VERSION = re.compile(r'(class \w+ extends P\.DederPlugin \{[^{}]*?\n  version: String = ")([^"]+)(")')


def fail(message: str):
    sys.exit(f"error: {message}")


def git(*args: str) -> str:
    return subprocess.run(["git", *args], cwd=ROOT, check=True, stdout=subprocess.PIPE, text=True).stdout


class Plugin:
    def __init__(self, schema: Path):
        self.schema = schema
        self.id = schema.parent.parent.name  # the directory and the module id, e.g. deder-packager
        self.name = self.id[len("deder-"):]  # the Pkl package, e.g. packager
        found = PLUGIN_VERSION.findall(schema.read_text(encoding="utf-8"))
        if len(found) != 1:
            fail(f"expected one plugin version in {schema.relative_to(ROOT)}, found {len(found)}")
        self.version = found[0][1]

    @property
    def snapshot_only(self) -> bool:
        return self.version.endswith("-SNAPSHOT")

    def files_changed(self) -> bool:
        """What ends up in the plugin's JAR and Pkl package. Not its tests, examples or README."""
        paths = [f"{self.id}/{d}" for d in ("src", "resources", "pkl")]
        return bool(git("diff", "--name-only", f"v{self.version}", "HEAD", "--", *paths).strip())

    def set_version(self, version: str):
        text = self.schema.read_text(encoding="utf-8")
        self.schema.write_text(PLUGIN_VERSION.sub(rf"\g<1>{version}\g<3>", text), encoding="utf-8")
        # The dependency of a plugin without a release can have a placeholder: "...play@<version>"
        package = re.compile(rf'(/deder-plugins/pkl/{re.escape(self.name)}@)({VERSION.pattern}|<version>(?="))')
        for doc in (ROOT / "docs/content").rglob("*.md"):
            old = doc.read_text(encoding="utf-8")
            new = package.sub(rf"\g<1>{version}", old)
            if new != old:
                doc.write_text(new, encoding="utf-8")


def load_plugins() -> list[Plugin]:
    plugins = [Plugin(schema) for schema in sorted(ROOT.glob("deder-*/pkl/*Plugin.pkl"))]
    if not plugins:
        fail("no plugins found (expected deder-*/pkl/*Plugin.pkl)")
    return plugins


def build_configs(refs: list[str]) -> dict[str, dict]:
    """The evaluated deder.pkl of every ref.

    Only deder.pkl is taken from the ref, the rest of the tree is HEAD's. So a newer Deder, whose config schema has
    new fields, does not make every module look changed.
    """
    configs = {}
    with tempfile.TemporaryDirectory() as tmp:
        archive = subprocess.run(["git", "archive", "HEAD"], cwd=ROOT, check=True, stdout=subprocess.PIPE).stdout
        with tarfile.open(fileobj=io.BytesIO(archive)) as tar:
            tar.extractall(tmp)
        for ref in refs:
            Path(tmp, "deder.pkl").write_text(git("show", f"{ref}:deder.pkl"), encoding="utf-8")
            try:
                result = subprocess.run(
                    ["pkl", "eval", "-f", "json", "deder.pkl"],
                    cwd=tmp, stdout=subprocess.PIPE, stderr=subprocess.PIPE, text=True,
                )
            except FileNotFoundError:
                fail("the pkl CLI is needed to compare deder.pkl: https://pkl-lang.org/main/current/pkl-cli/")
            if result.returncode != 0:
                fail(f"cannot evaluate deder.pkl of {ref}, set the plugins' versions by hand:\n{result.stderr}")
            configs[ref] = json.loads(result.stdout)
    return configs


def module_config(config: dict, module_id: str):
    return next((m for m in config["modules"] if m["id"] == module_id), None)


def change_reasons(plugins: list[Plugin]) -> dict[str, str]:
    """Why each changed plugin needs a release, by plugin id. Each is compared with its own last release."""
    tags = set(git("tag").split())
    for p in plugins:
        if f"v{p.version}" not in tags:
            fail(f"{p.id} was last released as {p.version}, but there is no tag v{p.version} (try git fetch --tags)")
    bases = sorted({f"v{p.version}" for p in plugins})
    configs = build_configs([*bases, "HEAD"])
    head = configs["HEAD"]

    for base in bases:
        shared = [k for k in head if k != "modules" and head[k] != configs[base].get(k)]
        if shared:
            warn(f"deder.pkl's {', '.join(shared)} changed since {base}")
        if git("diff", "--name-only", base, "HEAD", "--", "PluginPklProject.pkl").strip():
            warn(f"PluginPklProject.pkl changed since {base}")

    reasons = {}
    for p in plugins:
        reason = []
        if p.files_changed():
            reason.append("files")
        if module_config(configs[f"v{p.version}"], p.id) != module_config(head, p.id):
            reason.append("build config")
        if reason:
            reasons[p.id] = f"{' and '.join(reason)} changed since {p.version}"
    return reasons


def warn(what: str):
    print(f"warning: {what}. It is shared by all plugins: use --include or --all if they need a release.", file=sys.stderr)


def prepare(args):
    if f"v{args.version}" in git("tag").split():
        fail(f"v{args.version} is already released")
    if git("status", "--porcelain", "--untracked-files=no").strip():
        fail("there are uncommitted changes, commit them first")
    plugins = load_plugins()
    unknown = {*args.include, *args.exclude} - {p.id for p in plugins}
    if unknown:
        fail(f"unknown plugins: {', '.join(sorted(unknown))}")
    both = set(args.include) & set(args.exclude)
    if both:
        fail(f"both included and excluded: {', '.join(sorted(both))}")

    def numbers(version: str):
        return [int(n) for n in version.split("-")[0].split(".")]

    newest = max(plugins, key=lambda p: numbers(p.version))
    if numbers(args.version) < numbers(newest.version):
        fail(f"{args.version} is older than {newest.id} {newest.version}")

    ready = [p for p in plugins if p.version == args.version]
    released = [p for p in plugins if not p.snapshot_only and p not in ready]
    reasons = {} if args.all or not released else change_reasons(released)

    selected = 0
    for p in plugins:
        if p in ready:
            selected += 1
            print(f"  {p.id}: already set to {args.version}")
            continue
        reason = "--all" if args.all else "--include" if p.id in args.include else reasons.get(p.id)
        if p.id in args.exclude:
            if reason:
                print(f"  {p.id}: excluded ({reason})")
        elif reason:
            selected += 1
            print(f"  {p.id}: {p.version} -> {args.version} ({reason})")
            if not args.dry_run:
                p.set_version(args.version)
    if not selected:
        print("No plugin changed, nothing to release.")
    elif args.dry_run:
        print(f"{selected} of {len(plugins)} plugins would be released.")
    else:
        print(f"{selected} of {len(plugins)} plugins to release. Review the diff, commit it, and tag v{args.version}.")


def list_plugins(args):
    plugins = load_plugins()
    selected = [p for p in plugins if p.version == args.version]
    if not selected:
        fail(f"no plugin has the version {args.version}: run scripts/release.py prepare {args.version} before tagging")
    # Snapshot-only plugins have no JAR to release, but their Pkl packages are published with every release
    if args.with_snapshot_only:
        selected += [p for p in plugins if p.snapshot_only]
    for p in selected:
        print(p.id)


def version_arg(value: str) -> str:
    if not VERSION.fullmatch(value) or value.endswith("-SNAPSHOT"):
        raise argparse.ArgumentTypeError(f"not a release version: {value} (expected e.g. 0.11.0)")
    return value


def main():
    parser = argparse.ArgumentParser(description="Releases only the plugins that changed.")
    commands = parser.add_subparsers(dest="command", required=True)

    p = commands.add_parser("prepare", help="set the version of the plugins that changed since their last release")
    p.add_argument("version", type=version_arg)
    p.add_argument("--all", action="store_true", help="all plugins, also unchanged and snapshot-only ones")
    p.add_argument("--include", action="append", default=[], metavar="PLUGIN", help="also this one, e.g. deder-avro")
    p.add_argument("--exclude", action="append", default=[], metavar="PLUGIN", help="not this one, even if it changed")
    p.add_argument("--dry-run", action="store_true", help="only print what would be released")
    p.set_defaults(run=prepare)

    p = commands.add_parser("list", help="print the plugins that a release publishes")
    p.add_argument("version", type=version_arg)
    p.add_argument("--with-snapshot-only", action="store_true", help="also the plugins without a release yet")
    p.set_defaults(run=list_plugins)

    args = parser.parse_args()
    args.run(args)


if __name__ == "__main__":
    main()
