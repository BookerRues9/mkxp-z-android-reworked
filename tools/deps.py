#!/usr/bin/env python3
"""Versions manager for mkxp-z Android (and the other ports).

deps.json is the single source of truth.

  python3 tools/deps.py env              shell exports for get_deps.sh
  python3 tools/deps.py ci-env           KEY=value lines for $GITHUB_ENV
  python3 tools/deps.py sync             write deps.json versions into the Gradle files
  python3 tools/deps.py check [--apply] [--sdk-list FILE] [--report FILE]
                                         look for newer versions (and apply them)

Works on Windows, macOS and Linux (Python 3.8+, git on PATH). No extra modules.
"""
import json
import os
import re
import subprocess
import sys
import urllib.request

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
DEPS = os.path.join(ROOT, "deps.json")

ENV_NAMES = {"ruby": "RUBY_VERSION_BRANCH"}


def env_name(key):
    return ENV_NAMES.get(key, key.upper().replace("-", "_") + "_VERSION")


def load():
    with open(DEPS, encoding="utf-8") as f:
        return json.load(f)


def save(d):
    with open(DEPS, "w", encoding="utf-8", newline="\n") as f:
        json.dump(d, f, indent=2, ensure_ascii=False)
        f.write("\n")


def vkey(s):
    """Sort key for versions like release-2.32.10, v1.3.6, openssl-3.5.9."""
    return [int(x) for x in re.findall(r"\d+", s)]


# ------------------------------------------------------------------- env
def cmd_env(d):
    out = []
    for k, v in d["native"].items():
        out.append(f'export {env_name(k)}="${{{env_name(k)}:-{v["version"]}}}"')
    a = d["android"]
    for n, v in (("ANDROID_NDK_VERSION", a["ndk"]["version"]), ("ANDROID_PLATFORM", f"android-{a['compileSdk']}"),
                 ("ANDROID_BUILD_TOOLS", a["buildTools"]), ("JDK_VERSION", a["jdk"])):
        out.append(f'export {n}="${{{n}:-{v}}}"')
    print("\n".join(out))


def cmd_ci_env(d):
    """KEY=value lines for $GITHUB_ENV."""
    for line in _env_pairs(d):
        print(f"{line[0]}={line[1]}")


def _env_pairs(d):
    a = d["android"]
    pairs = [(env_name(k), v["version"]) for k, v in d["native"].items()]
    pairs += [("ANDROID_NDK_VERSION", a["ndk"]["version"]), ("ANDROID_PLATFORM", f"android-{a['compileSdk']}"),
              ("ANDROID_BUILD_TOOLS", a["buildTools"]), ("JDK_VERSION", a["jdk"]),
              ("RUBY_VERSION", d.get("tools", {}).get("hostRuby", "3.1"))]
    return pairs


# ------------------------------------------------------------------ sync
def sub_file(path, pattern, repl):
    p = os.path.join(ROOT, path)
    with open(p, encoding="utf-8") as f:
        s = f.read()
    n = re.sub(pattern, repl, s, flags=re.M)
    if n != s:
        with open(p, "w", encoding="utf-8", newline="\n") as f:
            f.write(n)
        print(f"  updated {path}")


def cmd_sync(d):
    a = d["android"]
    sub_file("app/build.gradle", r"compileSdk = \d+", f"compileSdk = {a['compileSdk']}")
    sub_file("app/build.gradle", r"targetSdk = \d+", f"targetSdk = {a['targetSdk']}")
    sub_file("app/build.gradle", r"minSdk = \d+", f"minSdk = {a['minSdk']}")
    sub_file("app/build.gradle", r"ndkVersion = '[^']*'", f"ndkVersion = '{a['ndk']['version']}'")
    sub_file("build.gradle", r"(id 'com.android.application' version ')[^']*(')", rf"\g<1>{a['agp']}\g<2>")
    sub_file("gradle/wrapper/gradle-wrapper.properties", r"gradle-[\d.]+-(bin|all)\.zip",
             f"gradle-{a['gradle']}-\\1.zip")


# ----------------------------------------------------------------- check
def git_refs(repo, kind):
    try:
        out = subprocess.run(["git", "ls-remote", f"--{kind}", repo], capture_output=True,
                             text=True, timeout=120).stdout
    except Exception as e:
        print(f"  ! {repo}: {e}", file=sys.stderr)
        return []
    refs = []
    for line in out.splitlines():
        ref = line.split("\t")[-1]
        ref = ref.replace("refs/tags/", "").replace("refs/heads/", "")
        if ref.endswith("^{}"):
            ref = ref[:-3]
        refs.append(ref)
    return sorted(set(refs), key=vkey)


def http(url):
    req = urllib.request.Request(url, headers={"User-Agent": "mkxpz-deps-updater"})
    with urllib.request.urlopen(req, timeout=60) as r:
        return r.read().decode("utf-8", "replace")


def latest_native(name, dep):
    pat = re.compile(dep.get("match", ".*"))
    if "repo" in dep:
        cands = [r for r in git_refs(dep["repo"], dep.get("refs", "tags")) if pat.match(r)]
    else:
        page = http(dep["url"])
        tb = re.escape(dep["tarball"]).replace(r"\{v\}", r"([\d.]+)")
        cands = sorted({m for m in re.findall(tb, page) if pat.match(m)}, key=vkey)
    return cands[-1] if cands else None


def latest_agp():
    xml = http("https://dl.google.com/dl/android/maven2/com/android/tools/build/gradle/maven-metadata.xml")
    vs = [v for v in re.findall(r"<version>([^<]+)</version>", xml) if re.fullmatch(r"[\d.]+", v)]
    return sorted(vs, key=vkey)[-1] if vs else None


def latest_gradle():
    return json.loads(http("https://services.gradle.org/versions/current")).get("version")


def cmd_check(d, apply, sdk_list, report):
    changes = []
    for name, dep in d["native"].items():
        try:
            new = latest_native(name, dep)
        except Exception as e:
            print(f"  ! {name}: {e}", file=sys.stderr)
            continue
        if new and vkey(new) > vkey(dep["version"]):
            changes.append((f"native.{name}", dep["version"], new))
            if apply:
                dep["version"] = new
    a = d["android"]
    try:
        agp = latest_agp()
        if agp and vkey(agp) > vkey(a["agp"]):
            changes.append(("android.agp", a["agp"], agp))
            if apply:
                a["agp"] = agp
    except Exception as e:
        print(f"  ! AGP: {e}", file=sys.stderr)
    try:
        g = latest_gradle()
        if g and vkey(g) > vkey(a["gradle"]):
            changes.append(("android.gradle", a["gradle"], g))
            if apply:
                a["gradle"] = g
    except Exception as e:
        print(f"  ! Gradle: {e}", file=sys.stderr)
    if sdk_list and os.path.isfile(sdk_list):
        with open(sdk_list, encoding="utf-8", errors="replace") as f:
            lst = f.read()
        plats = [int(x) for x in re.findall(r"platforms;android-(\d+)(?:\.\d+)?\b", lst)]
        if plats and max(plats) > a["compileSdk"]:
            changes.append(("android.compileSdk/targetSdk", a["compileSdk"], max(plats)))
            if apply:
                a["compileSdk"] = a["targetSdk"] = max(plats)
        bts = sorted({b for b in re.findall(r"build-tools;([\d.]+)\b", lst)}, key=vkey)
        if bts and vkey(bts[-1]) > vkey(a["buildTools"]):
            changes.append(("android.buildTools", a["buildTools"], bts[-1]))
            if apply:
                a["buildTools"] = bts[-1]
        # NDK only moves when Android 4.4 support has been dropped
        if a["minSdk"] >= 21:
            ndks = sorted({n for n in re.findall(r"ndk;([\d.]+)\b", lst)}, key=vkey)
            if ndks and vkey(ndks[-1]) > vkey(a["ndk"]["version"]):
                changes.append(("android.ndk", a["ndk"]["version"], ndks[-1]))
                if apply:
                    a["ndk"]["version"] = ndks[-1]
    lines = ["| Dependency | Current | New |", "|---|---|---|"]
    lines += [f"| {n} | {o} | {v} |" for n, o, v in changes]
    text = "\n".join(lines) if changes else "Everything is up to date."
    print(text)
    if report:
        with open(report, "w", encoding="utf-8") as f:
            f.write(text + "\n")
    if apply and changes:
        save(d)
        cmd_sync(d)
    return 0


def main():
    args = sys.argv[1:]
    if not args:
        print(__doc__)
        return 1
    d = load()
    if args[0] == "env":
        cmd_env(d)
    elif args[0] == "ci-env":
        cmd_ci_env(d)
    elif args[0] == "sync":
        cmd_sync(d)
    elif args[0] == "check":
        def opt(n):
            return args[args.index(n) + 1] if n in args else None
        return cmd_check(d, "--apply" in args, opt("--sdk-list"), opt("--report"))
    else:
        print(__doc__)
        return 1
    return 0


if __name__ == "__main__":
    sys.exit(main())
