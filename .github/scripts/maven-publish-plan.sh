#!/usr/bin/env bash
# Decide which modules a release actually has to publish.
#
# Ported from compose-preview-contracts (and compose-preview-daemon), where the same script runs;
# the rules below are its rules. Each coordinate-publish is about twenty files against a Maven
# Central file-count limit shared by all of yschimke's publishing repositories, so a release uploads
# only what changed.
#
# A module is published when:
#
#   1. a file under it changed since the tag IT last published at (not since the last release —
#      a module skipped for three releases is compared against its own baseline, so nothing is
#      ever missed by a gap), or
#   2. a module it depends on is being published, or
#   3. a shared build input changed, which can move every artifact at once — narrowed, for the
#      version catalog, to the modules whose build scripts name a changed entry (see SHARED below).
#
# Only shipped sources count for rule 1: a change confined to a module's test source sets
# (`src/test`, `src/jvmTest`, …) cannot reach its artifact and does not mark it dirty.
#
# Nothing is published yet: a coordinate Central has no baseline for is "never published" and
# publishes, so the very first release uploads every module.
#
# Rule 2 is what keeps the POMs honest, and it is deliberately coarser than it needs to be. A
# published POM names its project dependencies at *their* `project.version`, so a module may only
# be skipped while everything it depends on is also skipped; otherwise it would name a sibling
# version that was never uploaded — exactly the break compose-ai-tools shipped in v2.2.1 and paid
# for in yschimke/wear-m3-catalog#350. Propagating on any change rather than only on an ABI change
# costs about 6 percentage points (73% -> 67%) and needs no assumption about binary compatibility;
# tighten it only when the modules carry ABI dumps to prove the surface held.
#
# Every uncertainty resolves to "publish". Central refuses a second upload of a version, so an
# unnecessary publish costs quota while a wrongly-skipped one is unrepairable.
#
# Usage: maven-publish-plan.sh --head <ref> [--manifest <path>] [--from-bom]
#   --from-bom: read the published versions from the BOM, for an estimate. See `published_versions`.
# Output: one artifact id per line, on stdout. Diagnostics go to stderr.
set -euo pipefail

HEAD_REF=""
MANIFEST=""
WRITE_MANIFEST=""
FROM_BOM=""
while [ $# -gt 0 ]; do
  case "$1" in
    --head) HEAD_REF="$2"; shift 2 ;;
    --manifest) MANIFEST="$2"; shift 2 ;;
    --write-manifest) WRITE_MANIFEST="$2"; shift 2 ;;
    --from-bom) FROM_BOM=1; shift ;;
    *) echo "unknown argument: $1" >&2; exit 2 ;;
  esac
done
[ -n "$HEAD_REF" ] || { echo "--head is required" >&2; exit 2; }
[ -z "$MANIFEST" ] || [ -f "$MANIFEST" ] || { echo "no manifest at $MANIFEST" >&2; exit 2; }

python3 - "$HEAD_REF" "$MANIFEST" "$WRITE_MANIFEST" "$FROM_BOM" <<'PY'
import collections, functools, json, os, re, subprocess, sys, threading, time, urllib.error, urllib.request
try:
    import tomllib  # 3.11+
except ImportError:  # pragma: no cover - resolves to "publish everything"
    tomllib = None
from concurrent.futures import ThreadPoolExecutor
from xml.etree import ElementTree

GROUP_PATH = "ee/schimke/watchface"
CENTRAL = "https://repo1.maven.org/maven2"
# Asked when Central refuses. See `central_release`.
MIRROR = "https://storage.googleapis.com/maven-central/maven2"

head, manifest_path, write_manifest_path = sys.argv[1], sys.argv[2], sys.argv[3]
from_bom = bool(sys.argv[4])

# The BOM is not a module of its own in the plan's output: `printPublishTasks` publishes it with any
# non-empty set. A change confined to its own build script still has to publish it, so it is listed
# (by artifact id) when `bom/` moved since the BOM's own published version.
BOM, BOM_DIR = "watchface-tools-bom", "bom"

def git(*args):
    return subprocess.run(["git", *args], capture_output=True, text=True).stdout

settings = open("settings.gradle.kts", encoding="utf-8").read()
dirs = dict(re.findall(r'project\("(:[^"]+)"\)\.projectDir = file\("([^"]+)"\)', settings))
paths = re.findall(r'^include\("(:[^"]+)"\)', settings, re.M)

modules = {}   # artifactId -> directory
deps = {}      # artifactId -> [artifactId]
path_to_id = {}
for p in paths:
    d = dirs.get(p, p.lstrip(":").replace(":", "/"))
    try:
        text = open(d + "/build.gradle.kts", encoding="utf-8").read()
    except OSError:
        continue
    if 'watchface.maven-publishing")' not in text:
        continue
    aid = p.lstrip(":").replace(":", "-")
    modules[aid] = d
    path_to_id[p] = aid
    deps[aid] = [m.lstrip(":").replace(":", "-")
                 for m in re.findall(r'project\("(:[^"]+)"\)', text)]
deps = {a: [d for d in ds if d in modules] for a, ds in deps.items()}
unpublished_dirs = [dirs.get(p, p.lstrip(":").replace(":", "/")) for p in paths
                    if p not in path_to_id and p != ":bom"]

def ask(base, aid):
    """What the repository at `base` says the newest version of `aid` is: `(version, problem)`.

    `<release>` rather than `<latest>`: `latest` can name a snapshot on repositories that carry
    them, and a baseline that is not a real release would diff against a tag that does not exist.
    """
    try:
        with urllib.request.urlopen(f"{base}/{GROUP_PATH}/{aid}/maven-metadata.xml", timeout=30) as response:
            m = re.search(r"<release>([^<]+)</release>", response.read().decode("utf-8", "replace"))
        return (m.group(1), None) if m else (None, "names no release")
    except urllib.error.HTTPError as e:
        return None, f"said {e.code}"
    except Exception as e:  # noqa: BLE001 - any failure resolves to "publish"
        return None, f"did not answer ({e})"

def release_tags():
    """The version tagged at head, if any, and every release before it, newest first, as `(version, date)`."""
    number = lambda v: [int(n) for n in v.split(".")]
    at_head = git("rev-parse", f"{head}^{{commit}}").strip()
    here, earlier = None, []
    for line in git("for-each-ref", "--format=%(creatordate:unix) %(objectname) %(*objectname) %(refname:strip=2)", "refs/tags/v*").splitlines():
        date, *commits, tag = line.split()
        if not re.fullmatch(r"v\d+(\.\d+)*", tag):
            continue
        if at_head in commits:
            here = max(here or tag[1:], tag[1:], key=number)
        else:
            earlier.append((tag[1:], int(date)))
    return here, sorted((t for t in earlier if not here or number(t[0]) < number(here)), key=lambda t: number(t[0]), reverse=True)

def read_bom(version):
    """What the BOM at `version` pins, as `{artifact: version}`, or None and why it can't be read."""
    for base in (CENTRAL, MIRROR):
        try:
            with urllib.request.urlopen(f"{base}/{GROUP_PATH}/{BOM}/{version}/{BOM}-{version}.pom", timeout=30) as response:
                managed = ElementTree.fromstring(response.read()).find("{*}dependencyManagement/{*}dependencies")
            group = GROUP_PATH.replace("/", ".")
            return {d.findtext("{*}artifactId"): d.findtext("{*}version") for d in managed
                    if d.findtext("{*}groupId") == group}, None
        except urllib.error.HTTPError as e:
            problem = f"said {e.code}"
        except Exception as e:  # noqa: BLE001 - every module is looked up instead
            problem = f"did not answer ({e})"
    return None, problem

last_release_lock = threading.Lock()

@functools.lru_cache(maxsize=None)
def last_release():
    """The version of every module as of the release before head, from that release's BOM, or {}.

    A release that uploaded nothing has no BOM, so the one before it is read. The mirror runs about a
    day behind, so a BOM it lacks may still exist when the tag is under two days old: for a release
    that ends the search, and for an estimate it doesn't.
    """
    for version, date in release_tags()[1][:20]:
        pinned, problem = read_bom(version)
        if pinned:
            return {**pinned, BOM: version}
        if problem != "said 404" or (not from_bom and date > time.time() - 2 * 86400):
            print(f"  {BOM} {version} could not be read ({problem})", file=sys.stderr)
            return {}
    return {}

def central_release(aid):
    """The newest version of `aid` on Central, or None, which publishes it.

    Central rate-limits an address, which hosted runners share, and one over its limit gets 429, or
    404 for files that exist. Reading that as "never published" would upload the module for nothing,
    so Google's mirror of Central is asked next. The mirror runs about a day behind, so its answer is
    taken only when the BOM of the release before this one names the same version. Otherwise Central is
    asked again, a little later, and a module still in doubt publishes. A release always asks again
    first, since an earlier attempt at it may have uploaded this module. One that neither has, and
    that BOM doesn't name, is new.
    """
    for wait in (5, 15, 30, None):
        version, problem = ask(CENTRAL, aid)
        if version:
            return version
        version, missing = ask(MIRROR, aid)
        with last_release_lock:
            pinned = last_release().get(aid)
        releasing = release_tags()[0]
        if version and (version == releasing or (version == pinned and (wait is None or not releasing))):
            print(f"  {aid}: Central {problem}; taking {version} from Google's mirror", file=sys.stderr)
            return version
        if not pinned and problem == missing == "said 404":
            return None
        if wait is None:
            print(f"  {aid}: could not find its version (Central {problem}; Google's mirror {missing or 'has ' + version}; "
                  f"the last release's BOM {'names ' + pinned if pinned else 'does not name it'}); publishing", file=sys.stderr)
            return None
        time.sleep(wait)

def published_versions(aids):
    """The newest version on Central of each of `aids`; one that isn't there is left out.

    With `--from-bom` the last release's BOM names them all, so one request replaces one for each
    module. Only modules it doesn't name, which are new, are looked up. A release must not use it: if
    an earlier attempt failed part-way, the BOM can miss a version that is on Central, which refuses it
    a second time, or name one that never got there.
    """
    found = {aid: v for aid, v in last_release().items() if aid in aids and v} if from_bom else {}
    ask_for = sorted(set(aids) - set(found))
    # Eight at a time: Central serves these as static files.
    with ThreadPoolExecutor(max_workers=8) as pool:
        found.update((aid, v) for aid, v in zip(ask_for, pool.map(central_release, ask_for)) if v)
    if from_bom:
        print(f"  {len(aids) - len(ask_for)} versions from {BOM}, {len(ask_for)} looked up", file=sys.stderr)
    return found


if manifest_path:
    recorded = json.load(open(manifest_path, encoding="utf-8"))["modules"]
    print(f"  baseline: {manifest_path} ({len(recorded)} entries)", file=sys.stderr)
else:
    recorded = published_versions({*modules, BOM})
    print(f"  baseline: Maven Central ({len(recorded)} of {len(modules)} coordinates)",
          file=sys.stderr)

if write_manifest_path:
    with open(write_manifest_path, "w", encoding="utf-8") as f:
        json.dump(
            {
                "_comment": "The version each coordinate is published at on Maven Central. "
                            "Resolved at release time by .github/scripts/maven-publish-plan.sh "
                            "and NOT committed - Central is the source of truth.",
                "modules": dict(sorted(recorded.items())),
            },
            f,
            indent=2,
        )
        f.write("\n")


# ---- rule 3: shared build inputs ------------------------------------------------------------
#
# A shared build input can change any artifact, so by default it opens the gate for everything.
# Narrowings (from compose-preview-contracts#111): the version catalog is by far the most
# frequently changed shared input, almost always for one alias, and here most of it belongs to
# `push-app`, which publishes nothing.
#
#   * `build-logic/src/test/**` is build-logic's own test suite. It is not on the plugin classpath
#     and cannot reach an artifact.
#   * The Gradle wrapper and `build-logic/settings.gradle.kts` choose what runs the build, not what
#     goes in an artifact.
#   * `gradle/libs.versions.toml` is diffed entry by entry. A changed alias dirties only the
#     published modules whose build scripts name it. If a changed alias is named by anything that
#     reaches every module — build-logic, the root build, settings, a build script outside a
#     published module — or the diff cannot be read with confidence, everything publishes.
#
# Everything else under SHARED still publishes everything.
SHARED = re.compile(r"^(build-logic/|gradle/|gradlew|settings\.gradle\.kts$|build\.gradle\.kts$)")
CATALOG = "gradle/libs.versions.toml"
SHARED_IGNORED = re.compile(
    r"^(build-logic/src/test/|gradle/wrapper/|gradlew(\.bat)?$|build-logic/settings\.gradle\.kts$)")

# Test source sets, relative to a module directory: `src/test`, and the KMP / Android `…Test` ones
# (`src/commonTest`, `src/jvmTest`, `src/androidUnitTest`). None of them is packaged into a published
# artifact. `src/testFixtures` IS published by `java-test-fixtures`, and is deliberately not
# matched: the name has to END in `Test`.
TEST_SOURCES = re.compile(r"^src/(test|[A-Za-z0-9]+Test)/")

# `push-app` (and any other included project that does not publish) cannot reach a published
# artifact: its build script and sources are not inputs of any module. They are excluded from the
# catalog analysis, so a Renovate bump of a push-app-only dependency publishes nothing.
#
# The root build script is read with its `alias(libs.plugins.x) apply false` lines removed. Those
# only put a plugin on the root classpath; a module that applies the plugin names the alias in its
# own build script, which is what the analysis keys on.
APPLY_FALSE = re.compile(r"^\s*alias\(libs\.plugins\.[A-Za-z0-9_.]+\)\s+apply\s+false\s*$", re.M)


class Unsure(Exception):
    """Anything the plan cannot decide with confidence. Resolves to "publish everything"."""


def tag_exists(tag):
    return subprocess.run(["git", "rev-parse", "--verify", "-q", tag + "^{commit}"],
                          capture_output=True).returncode == 0


def norm(alias):
    # Gradle treats `-`, `_` and `.` in an alias as the same separator: `kotlinx-serialization-json`
    # is `libs.kotlinx.serialization.json`.
    return re.sub(r"[-_.]", ".", alias)


CATALOG_SECTIONS = ("versions", "libraries", "plugins", "bundles")


def load_catalog(rev):
    if tomllib is None:
        raise Unsure("this Python has no tomllib")
    proc = subprocess.run(["git", "show", f"{rev}:{CATALOG}"], capture_output=True, text=True)
    if proc.returncode != 0:
        raise Unsure(f"cannot read {CATALOG} at {rev}")
    try:
        return tomllib.loads(proc.stdout)
    except Exception as e:  # noqa: BLE001
        raise Unsure(f"cannot parse {CATALOG} at {rev}: {e}")


def resolve_catalog(cat):
    """{accessor: resolved entry}, with every `version.ref` replaced by the version it names.

    Resolving the refs is what makes "a changed version ref dirties every alias using it" fall out of
    a plain comparison: the entry's resolved value moves even though its own text did not.
    """
    versions = cat.get("versions", {})
    if not isinstance(versions, dict):
        raise Unsure("[versions] is not a table")
    out = {}
    for name, v in versions.items():
        out[f"libs.versions.{norm(name)}"] = v

    def resolve_entry(section, name, entry):
        if isinstance(entry, str):
            return entry
        if not isinstance(entry, dict):
            raise Unsure(f"[{section}] {name} has an unexpected shape")
        entry = dict(entry)
        v = entry.get("version")
        if isinstance(v, dict) and "ref" in v:
            if set(v) != {"ref"} or v["ref"] not in versions:
                raise Unsure(f"[{section}] {name} names an unknown version ref")
            entry["version"] = {"resolved": versions[v["ref"]]}
        return entry

    libraries = {}
    for name, entry in cat.get("libraries", {}).items():
        libraries[name] = resolve_entry("libraries", name, entry)
        out[f"libs.{norm(name)}"] = libraries[name]
    for name, entry in cat.get("plugins", {}).items():
        out[f"libs.plugins.{norm(name)}"] = resolve_entry("plugins", name, entry)
    for name, members in cat.get("bundles", {}).items():
        if not isinstance(members, list):
            raise Unsure(f"[bundles] {name} is not a list")
        by_norm = {norm(k): v for k, v in libraries.items()}
        if any(norm(m) not in by_norm for m in members):
            raise Unsure(f"[bundles] {name} names an unknown library")
        out[f"libs.bundles.{norm(name)}"] = [by_norm[norm(m)] for m in members]
    return out


def changed_aliases(tag):
    before, after = load_catalog(tag), load_catalog(head)
    for key in set(before) | set(after):
        if key not in CATALOG_SECTIONS and before.get(key) != after.get(key):
            raise Unsure(f"catalog section [{key}] changed and is not understood")
    a, b = resolve_catalog(before), resolve_catalog(after)
    return {k for k in set(a) | set(b) if a.get(k) != b.get(k)}


# Every way a script can name a catalog entry that is not a `libs.x.y` token. A literal lookup is
# mapped back to an accessor; anything that enumerates the catalog or computes the name cannot be.
LITERAL_LOOKUP = re.compile(r'\bfind(Version|Library|Plugin|Bundle)\(\s*"([^"]+)"\s*\)')
ANY_LOOKUP = re.compile(r"\bfind(Version|Library|Plugin|Bundle)\(")
ENUMERATION = re.compile(r"\b(versionAliases|libraryAliases|pluginAliases|bundleAliases)\b")
LOOKUP_PREFIX = {"Version": "libs.versions.", "Library": "libs.", "Plugin": "libs.plugins.",
                 "Bundle": "libs.bundles."}


def catalog_references(path, text):
    """The catalog accessors `text` names, as `libs.…` tokens."""
    refs = set(re.findall(r"\blibs\.[A-Za-z0-9_.]*[A-Za-z0-9_]", text))
    literal = LITERAL_LOOKUP.findall(text)
    if len(literal) != len(ANY_LOOKUP.findall(text)) or ENUMERATION.search(text):
        raise Unsure(f"{path} looks the catalog up by a name the plan cannot read")
    refs |= {LOOKUP_PREFIX[kind] + norm(name) for kind, name in literal}
    return refs


def uses(refs, accessor):
    # `libs.versions.kotlin.get()` names `libs.versions.kotlin`. The prefix match also counts
    # `libs.okio.fakefilesystem` as a use of `libs.okio` — an over-match, which only ever publishes.
    return any(r == accessor or r.startswith(accessor + ".") for r in refs)


def build_scripts():
    """{path: text} for every build script at head, and build-logic's main sources."""
    names = git("ls-tree", "-r", "--name-only", head).split("\n")
    out = {}
    for n in names:
        if SHARED_IGNORED.match(n) or unpublished_module(n):
            continue
        if n.endswith((".gradle.kts", ".gradle")) or (
                n.startswith("build-logic/src/main/") and n.endswith((".kt", ".kts", ".java"))):
            text = git("show", f"{head}:{n}")
            out[n] = APPLY_FALSE.sub("", text) if n == "build.gradle.kts" else text
    return out


def unpublished_module(path):
    """Is `path` inside an included project that does not publish (push-app)?"""
    return any(path.startswith(d.rstrip("/") + "/") for d in unpublished_dirs)


def owning_module(path):
    for aid, directory in modules.items():
        if path.startswith(directory.rstrip("/") + "/"):
            return aid
    return None


def catalog_impact(tag):
    """The published modules the catalog change `tag..head` can move.

    Raises Unsure for "everything": a changed alias reached by a shared script, or a diff the plan
    cannot read.
    """
    changed = changed_aliases(tag)
    if not changed:
        print(f"  {CATALOG} changed since {tag}, but no entry did", file=sys.stderr)
        return set()
    print(f"  {CATALOG} since {tag}: {', '.join(sorted(changed))}", file=sys.stderr)
    scripts = build_scripts()
    shared_refs = {}
    module_refs = collections.defaultdict(set)
    for path, text in scripts.items():
        refs = catalog_references(path, text)
        aid = owning_module(path)
        if aid is not None:
            module_refs[aid] |= refs
        else:
            shared_refs[path] = refs

    impacted = set()
    for accessor in sorted(changed):
        shared_users = sorted(p for p, refs in shared_refs.items() if uses(refs, accessor))
        if shared_users:
            raise Unsure(f"{accessor} is used by {', '.join(shared_users)}")
        users = {aid for aid, refs in module_refs.items() if uses(refs, accessor)}
        if users:
            print(f"  {accessor}: {', '.join(sorted(users))}", file=sys.stderr)
        impacted |= users
    return impacted


# Every changed-path listing below passes `--no-renames`. With rename detection on (git's default),
# `git diff --name-only` names only a moved file's DESTINATION, so a source moved from `src/main` into
# a test source set — or out of build-logic's main tree into `build-logic/src/test` — would read as
# a test-only change and be exempted. Both sides of the move have to be seen.


def changed_since(version, directory):
    """Did anything that ships from `directory` move between the tag for `version` and head?"""
    tag = f"v{version}"
    if not tag_exists(tag):
        print(f"  {directory}: no tag {tag}; publishing", file=sys.stderr)
        return True
    prefix = directory.rstrip("/") + "/"
    out = git("diff", "--no-renames", "--name-only", f"{tag}..{head}", "--", directory)
    out = [f for f in out.split("\n") if f]
    shipped = [f for f in out if not TEST_SOURCES.match(f.removeprefix(prefix))]
    if out and not shipped:
        print(f"  {directory}: only test sources changed since {tag}", file=sys.stderr)
    return bool(shipped)


shared_changed = False
catalog_dirty = {}  # version -> the modules whose baseline is that version and whose aliases moved
for version in sorted(set(recorded.values())):
    tag = f"v{version}"
    if not tag_exists(tag):
        print(f"  no tag {tag}", file=sys.stderr)
        shared_changed = True
        break
    files = [f for f in git("diff", "--no-renames", "--name-only", f"{tag}..{head}").split("\n") if f]
    shared = [f for f in files if SHARED.match(f) and not SHARED_IGNORED.match(f)]
    other = [f for f in shared if f != CATALOG]
    if other:
        print(f"  shared build input(s) changed since {tag}: {', '.join(other[:5])}",
              file=sys.stderr)
        shared_changed = True
        break
    if CATALOG in shared:
        try:
            catalog_dirty[version] = catalog_impact(tag)
        except Unsure as e:
            print(f"  {e}", file=sys.stderr)
            shared_changed = True
            break

if shared_changed:
    print("  a shared build input changed; publishing every module", file=sys.stderr)
    for aid in sorted(modules):
        print(aid)
    sys.exit(0)

dirty = set()
for aid, directory in modules.items():
    if aid not in recorded:
        print(f"  {aid}: never published; publishing", file=sys.stderr)
        dirty.add(aid)
    elif aid in catalog_dirty.get(recorded[aid], ()):
        dirty.add(aid)
    elif changed_since(recorded[aid], directory):
        dirty.add(aid)

# Rule 2: anything depending on a dirty module is dirty too, transitively.
rev = collections.defaultdict(set)
for aid, ds in deps.items():
    for d in ds:
        rev[d].add(aid)
stack = list(dirty)
while stack:
    m = stack.pop()
    for r in rev.get(m, ()):
        if r not in dirty:
            dirty.add(r)
            stack.append(r)

print(f"  {len(dirty)} of {len(modules)} modules publish", file=sys.stderr)
out = set(dirty)
if not dirty and BOM in recorded and changed_since(recorded[BOM], BOM_DIR):
    print(f"  {BOM_DIR}: changed since v{recorded[BOM]}; publishing the BOM alone", file=sys.stderr)
    out.add(BOM)
for aid in sorted(out):
    print(aid)
PY
