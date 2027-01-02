#!/usr/bin/env python3
# SPDX-License-Identifier: EUPL-1.2
"""Writes the licence notices of the released APK and the library tables in docs/third-party.md.

scripts/notices.py              write both files
scripts/notices.py --check      fail if one of them is out of date
scripts/notices.py --classpath  fail if ANDROID differs from the libraries of the release APK; stdin:
                                ./gradlew -q :app:dependencies --configuration releaseRuntimeClasspath

Needs cargo. The allowed licences are read from CONTRIBUTING.md.
"""
import collections
import difflib
import json
import pathlib
import re
import subprocess
import sys
import textwrap

ROOT = pathlib.Path(__file__).resolve().parent.parent
ENGINE = ROOT / "engine"
NOTICES = ROOT / "app/src/main/assets/THIRD-PARTY-NOTICES.txt"
DOCS = ROOT / "docs/third-party.md"
MARKS = "<!-- written by scripts/notices.py: begin -->\n", "<!-- written by scripts/notices.py: end -->"
TARGETS = "aarch64-linux-android", "armv7-linux-androideabi"
WIDTH = 100
RULE = 72  # fits the About screen of a tablet

Library = collections.namedtuple("Library", "names source author licence")

AOSP = "The Android Open Source Project"
JETBRAINS = "2010-2024 JetBrains s.r.o and respective authors and developers"
APACHE = "Apache-2.0"

# Maven groups in the APK.
ANDROID = [
    Library(["androidx.activity", "androidx.annotation", "androidx.arch.core", "androidx.autofill",
             "androidx.collection", "androidx.compose.animation", "androidx.compose.foundation",
             "androidx.compose.material", "androidx.compose.material3", "androidx.compose.runtime",
             "androidx.compose.ui", "androidx.concurrent", "androidx.core", "androidx.customview",
             "androidx.emoji2", "androidx.graphics", "androidx.interpolator", "androidx.lifecycle",
             "androidx.navigationevent", "androidx.profileinstaller", "androidx.savedstate",
             "androidx.startup", "androidx.tracing", "androidx.versionedparcelable", "androidx.window"],
            "https://github.com/androidx/androidx", AOSP, APACHE),
    Library(["com.google.guava"], "https://github.com/google/guava", "The Guava Authors", APACHE),
    Library(["org.jetbrains"], "https://github.com/JetBrains/java-annotations", "JetBrains s.r.o.", APACHE),
    Library(["org.jetbrains.kotlin"], "https://github.com/JetBrains/kotlin", JETBRAINS, APACHE),
    Library(["org.jetbrains.kotlinx"], "https://github.com/Kotlin", JETBRAINS, APACHE),
    Library(["org.jspecify"], "https://github.com/jspecify/jspecify", "The JSpecify Authors", APACHE),
]

# Linked or copied code that neither Cargo nor Gradle lists.
PARTS = [
    Library(["Rust standard library"], "https://github.com/rust-lang/rust",
            "The Rust Project Developers", "MIT OR Apache-2.0"),
    Library(["compiler_builtins (in the Rust standard library)"], "https://github.com/rust-lang/compiler-builtins",
            "The compiler-builtins and LLVM contributors", "MIT AND Apache-2.0 WITH LLVM-exception"),
    Library(["libunwind (Android NDK)"], "https://github.com/llvm/llvm-project",
            "The LLVM contributors", "Apache-2.0 WITH LLVM-exception"),
    Library(["Bionic start files (Android NDK)"], "https://android.googlesource.com/platform/bionic",
            AOSP, "BSD-2-Clause"),
    Library(["GWT and Guava code (in kotlin-stdlib)"], "https://github.com/JetBrains/kotlin/tree/master/license",
            "Google Inc., The Guava Authors", APACHE),
    Library(["Boost math functions (in kotlin-stdlib)"], "https://www.boost.org",
            "Eric Ford & Hubert Holin", "BSL-1.0"),
    Library(["ThreeTen backport (in kotlin-stdlib)"], "https://github.com/ThreeTen/threetenbp",
            "Stephen Colebourne & Michael Nascimento Santos", "BSD-3-Clause"),
]
# Texts for PARTS and the font, with their copyright lines.
TEXTS = ROOT / "scripts/licences"
PART_TEXTS = {"BSD-2-Clause": "bionic.txt", "BSD-3-Clause": "threetenbp.txt"}

# Where the licence files of a repository do not tell.
HOLDERS = {
    "https://github.com/emk/cesu8-rs": ["Copyright Eric Kidd", "Copyright 2014 The Rust Project Developers"],
    "https://github.com/naturelle137/grand-coach": ["Copyright (c) 2026 naturelle137 and contributors"],
}
# Used where a crate offers a choice: one shared text, then the shortest.
PREFERRED = ["Apache-2.0", "MIT"]
# How to recognise the text of a licence among the files of a crate.
SIGNS = {
    "Apache-2.0": "Apache License Version 2.0, January 2004",
    "MIT": "Permission is hereby granted, free of charge, to any person obtaining a copy",
    "MPL-2.0": "Mozilla Public License Version 2.0",
    "Zlib": "This software is provided 'as-is', without any express or implied warranty",
}

INTRO = """\
GRAND-SKAT: LICENCES AND NOTICES

Program: Copyright (c) 2026-2027 naturelle137 and contributors, licensed under the EUPL-1.2 (last
text in this file). Source code: https://github.com/naturelle137/Grand-Skat

Pictures, cards, sounds, voices, texts and the card-play model: Copyright (c) 2026-2027
naturelle137 and contributors, licensed under CC BY-SA 4.0,
https://creativecommons.org/licenses/by-sa/4.0/
The model, the suit symbols and two card backs come from Grand-Coach,
https://github.com/naturelle137/grand-coach; only colours of the symbols were changed. Scenes,
opponents and court figures were made with an image model and edited, the voices with a speech model;
they belong to no real person. Cards, shuffling, knock, pub and fire are made from recordings in the
public domain (CC0-1.0, CC-PDM-1.0).

Everything else in the app is listed below, unchanged and with its licence. Where a library offers a
choice of licences, it is used under the one it is listed under. The source code of a Rust crate is
at https://crates.io/crates/NAME/VERSION, that of the Grand-Coach crates at the address above.
"""
PARTS_NOTE = """\
Apache-2.0, MIT: texts above. LLVM-exception: https://spdx.org/licenses/LLVM-exception.html
BSL-1.0 asks for no notice in compiled programs: https://www.boost.org/LICENSE_1_0.txt
"""


def allowed():
    """The licences for code in CONTRIBUTING.md."""
    text = (ROOT / "CONTRIBUTING.md").read_text(encoding="utf-8")
    item = re.search(r"^- \*\*Code and libraries\*\*(.*?)(?=^- |^$)", text, re.S | re.M)
    found = re.findall(r"`([^`]+)`", item[1]) if item else []
    return found or sys.exit("CONTRIBUTING.md: no list of licences for code and libraries")


def choose(expression, permitted):
    """The licences under which a library is used, None if the policy forbids it.

    >>> choose("MIT/Apache-2.0", ["MIT", "Apache-2.0"])
    ['Apache-2.0']
    >>> choose("(GPL-3.0-only OR MIT) AND Zlib", ["MIT", "Zlib"])
    ['MIT', 'Zlib']
    >>> choose("MIT AND GPL-3.0-only", ["MIT"])
    >>> choose("Apache-2.0 WITH LLVM-exception", ["Apache-2.0"])
    """
    tokens = re.findall(r"[()]|[\w.+-]+(?: WITH [\w.-]+)?", (expression or "").replace("/", " OR "))

    def rank(option):
        return [PREFERRED.index(x) if x in PREFERRED else len(PREFERRED) + permitted.index(x) for x in option]

    def either():
        options = [both()]
        while tokens[:1] == ["OR"]:
            tokens.pop(0)
            options.append(both())
        return min((x for x in options if x), key=rank, default=None)

    def both():
        parts = [one()]
        while tokens[:1] == ["AND"]:
            tokens.pop(0)
            parts.append(one())
        return sorted({x for part in parts for x in part}) if all(parts) else None

    def one():
        token = tokens.pop(0) if tokens else ""
        if token == "(":
            inner = either()
            tokens.pop(0)
            return inner
        return [token] if token in permitted else None

    return either()


def cargo(*args):
    run = subprocess.run(["cargo", *args], cwd=ENGINE, stdout=subprocess.PIPE, encoding="utf-8")
    return run.stdout if run.returncode == 0 else sys.exit(f"cargo {args[0]} failed")


def crates():
    """The packages linked into the engine for TARGETS.

    `cargo metadata` also lists inactive optional dependencies, `cargo tree` knows no directories.
    """
    found = {}
    for target in TARGETS:
        tree = cargo("tree", "--locked", "--edges", "normal,no-proc-macro", "--target", target,
                     "--prefix", "none", "--format", "{p}")
        linked = {tuple(line.split()[:2]) for line in tree.splitlines() if line}
        meta = json.loads(cargo("metadata", "--locked", "--format-version", "1", "--filter-platform", target))
        for package in meta["packages"]:
            if (package["name"], "v" + package["version"]) in linked and package["id"] != meta["resolve"]["root"]:
                found[package["name"], package["version"]] = package
    return [found[key] for key in sorted(found)]


def files(package):
    """Licence, copyright and notice files of a crate."""
    folder = pathlib.Path(package["manifest_path"]).parent
    return [x.read_text(encoding="utf-8") for x in sorted(folder.iterdir())
            if x.is_file() and re.match(r"(un)?licen[cs]e|copying|copyright|notice", x.name, re.I)]


def flat(text):
    return " ".join(text.replace("`", "'").split())


def unique(lines):
    """Without repetitions that differ only in "(c)", case or dots."""
    return list({re.sub(r"\(c\)|©|[\s.]", "", x.lower()): x for x in reversed(lines)}.values())[::-1]


def holder(line):
    """The name in a copyright line, "" if there is none."""
    name = re.match(r"(?:portions )?copyright\b(?:\s|\(c\)|©|[\d,.-])*(.*)", line, re.I)
    return name[1] if name and len(name[0]) - len(name[1]) > len("copyright ") - 1 else ""


def copyrights(texts):
    """The copyright lines of some licence files, without the blanks of the Apache template."""
    lines = (" ".join(line.split()) for text in texts for line in text.splitlines())
    return unique([x for x in lines if re.match(r"(portions )?copyright (.*\d{4}|\(c\)|©)", x, re.I)
                   and re.search(r"\w", holder(x)) and not re.search(r"[\[{<]y", x)])


def people(package):
    """The authors of a crate without their addresses."""
    found = (re.sub(r"\s*(<[^>]*>|\(@[^)]*\)|\S+@\S+)", "", x).strip() for x in package["authors"])
    return [x for x in found if x]


def repository(package):
    url = package["repository"] or f"https://crates.io/crates/{package['name']}"
    return re.match(r"https://[^/]+/[^/]+/[^/]+?(?=\.git$|/|$)", url)[0]


def body(text):
    """A licence text without what differs between projects: title, copyright lines, layout."""
    kept = (x for x in text.splitlines()
            if not re.match(r"\W*(copyright (.*\d{4}|\(c\)|©)|all rights reserved)", x, re.I))
    return re.sub(r"^(the )?mit licen[sc]e( \(mit\))? ", "", flat("\n".join(kept)).lower())


def wrap(text, indent=""):
    return textwrap.fill(text, WIDTH, initial_indent=indent, subsequent_indent=indent, break_long_words=False,
                         break_on_hyphens=False)


def section(title, *blocks):
    line = "=" * RULE
    return "\n\n".join([f"{line}\n{wrap(title)}\n{line}", *(x.strip("\n") for x in blocks)]) + "\n"


def listing(groups):
    """Names, each group followed by its copyright lines."""
    return "\n".join("\n".join([wrap(", ".join(group)), *(wrap(x, "    ") for x in lines)]).replace("~", " ")
                     for group, lines in groups)


def notices(used, texts, owners):
    """The notices, sorted by licence: {licence: packages}, {package id: files}, {package id: copyright lines}."""
    def label(package):
        return f"{package['name']}~{package['version']}"

    def grouped(packages):
        groups = collections.defaultdict(list)
        for p in packages:
            groups[tuple(owners[p["id"]])].append(label(p))
        return listing(sorted((group, lines) for lines, group in groups.items()))

    def titled(licence, packages):
        return f"{licence}: {', '.join(map(label, packages))}".replace("~", " ")

    def own(name):
        return (TEXTS / name).read_text(encoding="utf-8")

    def apache(text):
        return SIGNS[APACHE] in flat(text)[:60]

    shared = collections.Counter(x for p in used[APACHE] for x in texts[p["id"]] if apache(x))
    result = [
        INTRO,
        section("OFL-1.1: font Bitter", own("bitter.txt")),
        section(APACHE, "Android libraries", listing((x.names, ["Copyright " + x.author]) for x in ANDROID),
                "Rust crates", grouped(used[APACHE]), "-" * RULE, min(shared, key=lambda x: (-shared[x], x))),
    ]
    for licence in sorted(set(used) - {APACHE, "EUPL-1.2"}, key=lambda x: (x not in PREFERRED, x)):
        if licence not in SIGNS:
            sys.exit(f"{licence}: add its first words to SIGNS in scripts/notices.py")
        variants = collections.defaultdict(list)
        for p in used[licence]:
            text = next((x for x in texts[p["id"]] if SIGNS[licence] in flat(x)), "")
            variants[body(text)].append((p, text))
        # Crates without a file go to the most common text.
        common = max(filter(None, variants), key=lambda x: (len(variants[x]), x), default=None)
        if common is None:
            sys.exit(f"{licence}: no crate has the text")
        variants[common] += variants.pop("", [])
        for _, group in sorted(variants.items(), key=lambda x: (-len(x[1]), x[0])):
            packages, text = [p for p, _ in group], min(x for _, x in group if x)
            if len(group) == 1:
                # libm also quotes the Apache licence.
                text = re.sub(r"^ +Apache License\n.*?\n +limitations under the License\.$", "[text of Apache-2.0]",
                              text, flags=re.S | re.M)
                result.append(section(titled(licence, packages), text))
            else:
                text = "\n".join(x for x in text.splitlines() if " ".join(x.split()) not in copyrights([text]))
                result.append(section(licence, grouped(packages), "-" * RULE, text))
    parts = listing(([f"{x.names[0]}: {x.licence}"], ["Copyright " + x.author]) for x in PARTS)
    result.append(section("Parts of the compilers and of the libraries above", parts, PARTS_NOTE))
    result += [section(licence, own(name)) for licence, name in PART_TEXTS.items()]
    result.append(section(titled("EUPL-1.2: Grand-Skat and, from Grand-Coach", used["EUPL-1.2"]),
                          (ROOT / "LICENSE").read_text(encoding="utf-8")))
    return re.sub(r"\n{4,}", "\n\n\n", re.sub(r"[ \t]+$", "", "\n".join(result), flags=re.M))


def tables(packages, owners):
    """The library tables for docs/third-party.md; crates of one repository share a row."""
    rows = collections.defaultdict(lambda: ([], []))
    for p in packages:
        names, authors = rows[repository(p), re.sub(r" ?/ ?", " OR ", p["license"])]
        names.append(f"`{p['name']}`")
        authors += people(p) or [holder(x) or "project contributors" for x in owners[p["id"]]]
    crate_rows = [Library(unique(names), source, ", ".join(unique(authors)), licence)
                  for (source, licence), (names, authors) in rows.items()]
    return "".join(
        f"\n### {title}\n\n| Name | Source | Author | Licence |\n|---|---|---|---|\n" + "".join(
            f"| {', '.join(x.names)} | <{x.source}> | {x.author} | {x.licence} |\n" for x in libraries)
        for title, libraries in (("Android libraries (Maven groups)", ANDROID),
                                 ("Rust crates", sorted(crate_rows)),
                                 ("Parts of the compilers and of the libraries above", PARTS))) + "\n"


def build():
    """The contents of both files."""
    permitted, packages = allowed(), crates()
    used, problems = collections.defaultdict(list), []
    for name, licence, package in [(f"{p['name']} {p['version']}", p["license"], p) for p in packages] + [
            (x.names[0], x.licence, None) for x in ANDROID + PARTS]:
        chosen = choose(licence, permitted)
        if not chosen:
            problems.append(f"{name}: licence {licence} is not allowed, see CONTRIBUTING.md")
        elif package:
            for x in chosen:
                used[x].append(package)
    if problems:
        sys.exit("\n".join(problems))

    texts, siblings = {p["id"]: files(p) for p in packages}, collections.defaultdict(list)
    for p in packages:
        siblings[repository(p)] += texts[p["id"]]
    owners = {p["id"]: HOLDERS.get(repository(p)) or copyrights(texts[p["id"]]) or copyrights(siblings[repository(p)])
              or ["Authors: " + (", ".join(people(p)) or "contributors of " + repository(p))] for p in packages}

    before, rest = DOCS.read_text(encoding="utf-8").split(MARKS[0])
    return {NOTICES: notices(used, texts, owners),
            DOCS: before + MARKS[0] + tables(packages, owners) + MARKS[1] + rest.split(MARKS[1])[1]}


def check():
    stale = False
    for path, new in build().items():
        old = path.read_text(encoding="utf-8") if path.exists() else ""
        name = str(path.relative_to(ROOT))
        diff = list(difflib.unified_diff(old.splitlines(), new.splitlines(), name, "expected", lineterm="", n=0))
        if diff or old != new:
            stale = True
            print(f"{name} is out of date, run scripts/notices.py", *diff[:40], sep="\n")
    return stale


def classpath(listing):
    nodes = re.findall(r"^[ |]*[+\\]--- ([\w.-]+):([\w.-]+)(?!.*\(c\)$)", listing, re.M)
    linked = {group for group, name in nodes if not name.endswith("-bom")}
    known = {name for library in ANDROID for name in library.names}
    for group in sorted(linked - known):
        print(f"{group}: in the APK, but not in ANDROID (scripts/notices.py); check its licence")
    for group in sorted(known - linked):
        print(f"{group}: in ANDROID (scripts/notices.py), but not in the APK")
    return linked != known


def main(args):
    if args == ["--check"]:
        return check()
    if args == ["--classpath"]:
        return classpath(sys.stdin.read())
    if args:
        sys.exit(__doc__)
    for path, text in build().items():
        path.write_text(text, encoding="utf-8", newline="\n")
        print(path.relative_to(ROOT))
    return False


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
