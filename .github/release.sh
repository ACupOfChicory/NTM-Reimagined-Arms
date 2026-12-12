#!/usr/bin/env bash
# Builds one branch of NTM Reimagined Arms and releases it when its CHANGELOG has a new heading
# (.github/workflows/build.yml runs `release.sh ci`). The same file is on every branch; the branch picks the target.
#
#   release.sh target <branch>                 the targets a branch builds (main: 26.2, 1.21.1-de, 1.7.10; 1.12.2)
#   release.sh deps <target> <tree>            fetches the jars of .github/deps.tsv into the tree, checked by sha256
#   release.sh build <target> <tree>          builds the tree with Gradle, then prints the mod's jar
#   release.sh heading <target>                the newest release heading of CHANGELOG.md for the target, or nothing
#   release.sh commit <heading>                the first commit (first parents) whose CHANGELOG.md has that heading
#   release.sh notes <target> <heading> <commit>   the release text
#   release.sh ci                              all of it, in the workflow
#
# A release is a new heading "## X<build>" at the top of CHANGELOG.md (main) or "## X<B>.<P>" (a port; the headings
# main's merges bring along have no dot and are skipped there). Main builds three targets from one tree (Stonecutter:
# 26.2 and the 1.21.1-de node; the 1.7.10 port's own build in port/1.7.10), each released under its own tag from the
# same heading; a port only from its SINCE on. 1.7.10 is built last: 26.2 is released before a port's build can fail.
# A heading is released from the commit that brought it in, and the version Gradle counts there must be the heading,
# or the run fails. A tag that is already there means it was released: nothing to do.
set -euo pipefail
# a failure inside $(...) stops the script too (bash clears -e there otherwise)
shopt -s inherit_errexit

HERE=$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)
REPO_URL="https://github.com/${GITHUB_REPOSITORY:-ACupOfChicory/NTM-Reimagined-Arms}"

die() { echo "::error::$*" >&2; exit 1; }

# the settings of a target: where it builds, what its jar and tags are called
conf() {
    case "$1" in
        26.2)
            # :26.2 and :core by name: a bare build would build the 1.21.1-de node too once DE's jar is there
            DIR=.; ARGS=(:core:build :26.2:build -PnoAssets); LIBS=versions/26.2/build/libs; SUFFIX=-mc26.2; HEAD_RE='X[0-9]+'
            BRANCH=main; TITLE="26.2 NeoForge"; MC="Minecraft 26.2 (NeoForge)"; PORT=; SINCE=0
            # core/ (the code every version shares) has its own tests, built without Minecraft
            TESTS=(versions/26.2/build/test-results/test core/build/test-results/test); RETEST=() ;;
        1.7.10)
            # main's own build under port/1.7.10 (not the old port/1.7.10-forge branch); its headings are main's.
            # SINCE: not released until the owner's word; set to the first heading then
            DIR=port/1.7.10; ARGS=(build); LIBS=port/1.7.10/build/libs; SUFFIX=-mc1.7.10-forge; HEAD_RE='X[0-9]+'
            BRANCH=main; TITLE="1.7.10 Forge"; MC="Minecraft 1.7.10 (Forge)"; PORT=1; SINCE=999999
            TESTS=(build/test-results/test build/test-results/test25); RETEST=(test test25) ;;
        1.12.2)
            DIR=port/1.12.2; ARGS=(build); LIBS=port/1.12.2/build/libs; SUFFIX=-mc1.12.2-ce; HEAD_RE='X[0-9]+\.[0-9]+'
            BRANCH=port/1.12.2-ce; TITLE="1.12.2 Forge and Cleanroom"; MC="Minecraft 1.12.2 (Forge and Cleanroom)"; PORT=1; SINCE=0
            TESTS=(build/test-results/test build/test-results/test25); RETEST=(test test25) ;;
        1.21.1-de)
            # the Stonecutter node of main (versions/1.21.1-de), not the old port/1.21.1-de branch; its headings are
            # main's. SINCE: 1.21.1 not released until the owner's word; set to the first heading then (the headings
            # up to X2929 were built without the node)
            DIR=.; ARGS=(:1.21.1-de:build); LIBS=versions/1.21.1-de/build/libs; SUFFIX=-mc1.21.1-de; HEAD_RE='X[0-9]+'
            BRANCH=main; TITLE="1.21.1 NeoForge, NTM: Decentralized Edition"
            MC="Minecraft 1.21.1 (NeoForge) with NTM: Decentralized Edition"; PORT=1; SINCE=999999
            TESTS=(versions/1.21.1-de/build/test-results/test); RETEST=() ;;
        *) die "unknown target '$1'" ;;
    esac
}

# a branch and the ci/ branch that tries the workflow out for it
target() {
    case "$1" in
        main|ci/releases) echo 26.2 1.21.1-de 1.7.10 ;;
        port/1.7.10-forge|ci/releases-1.7.10) echo 1.7.10 ;;
        port/1.12.2-ce|ci/releases-1.12.2) echo 1.12.2 ;;
        ci/releases-1.21.1-de) echo 1.21.1-de ;;
        *) ;;
    esac
}

sha() { sha256sum "$1" | cut -d' ' -f1; }

deps() {
    local t=$1 tree=$2 cache=${DEPS_CACHE:-$HOME/.cache/ntm-arms-deps} target path src want
    mkdir -p "$cache"
    while IFS=$'\t' read -r target path src want; do
        [[ -z "$target" || "$target" == \#* || "$target" != "$t" ]] && continue
        mkdir -p "$(dirname "$tree/$path")"
        if [[ "$src" == jar:* ]]; then
            local inner=${src#jar:}
            unzip -p "$tree/${inner%%!/*}" "${inner#*!/}" > "$tree/$path" || die "$path: no ${inner#*!/} in ${inner%%!/*}"
        elif [[ -f "$cache/$want" && "$(sha "$cache/$want")" == "$want" ]]; then
            cp "$cache/$want" "$tree/$path"
        else
            curl -fsSL --retry 3 --retry-delay 5 -A "NTM-Reimagined-Arms-CI" -o "$cache/$want.part" "$src" || die "$path: could not fetch $src"
            mv "$cache/$want.part" "$cache/$want"
            cp "$cache/$want" "$tree/$path"
        fi
        local got; got=$(sha "$tree/$path")
        [[ "$got" == "$want" ]] || die "$path: sha256 $got, expected $want (from $src)"
        echo "dep ok: $path"
    done < "$HERE/deps.tsv"
}

# Gradle output goes to stderr, the jar's path to stdout
build() {
    local t=$1 tree=$2 java=()
    conf "$t"
    # the JDKs setup-java put in: Gradle does not look in the runner's tool cache by itself
    local paths; paths=$(printf '%s,' ${JAVA_HOME_8_X64:-} ${JAVA_HOME_21_X64:-} ${JAVA_HOME_25_X64:-}); paths=${paths%,}
    [[ -n "$paths" ]] && java=("-Porg.gradle.java.installations.paths=$paths")
    (cd "$tree/$DIR" && ./gradlew "${ARGS[@]}" ${java[@]+"${java[@]}"} --console=plain) >&2 || die "the build failed in $DIR"
    # the ports' tests of downgraded classes see no classes on a clean tree's first run ("NO-SOURCE"): jvmdg's
    # output list is taken before the classes are there. A second run finds them.
    if [[ ${#RETEST[@]} -gt 0 ]]; then
        (cd "$tree/$DIR" && ./gradlew "${RETEST[@]}" ${java[@]+"${java[@]}"} --console=plain) >&2 || die "the tests failed in $DIR"
    fi
    tests "$tree/$DIR" "${TESTS[@]}" >&2 || die "a test task of $DIR ran no test or a test failed"
    local jars; jars=$(find "$tree/$LIBS" -maxdepth 1 -type f -regextype posix-extended \
        -regex ".*/reimagined-arms-X[0-9]+(\.[0-9]+)?${SUFFIX//./\\.}\.jar")
    [[ $(printf '%s\n' "$jars" | grep -c .) -eq 1 ]] || die "expected one reimagined-arms-X*$SUFFIX.jar in $LIBS, found: ${jars:-none}"
    echo "$jars"
}

# what the tests did, from their reports: totals per task and the names of the skipped ones. Fails when one of the
# named result folders ran no test (none there, or all skipped) or a test failed.
tests() {
    python3 - "$@" <<'PY' | tee -a "${GITHUB_STEP_SUMMARY:-/dev/null}"
import glob, os, sys, xml.etree.ElementTree as E
root, want = sys.argv[1], sys.argv[2:]
bad = [w for w in want if not glob.glob(os.path.join(root, w, "*.xml"))]
for task in sorted(glob.glob(os.path.join(root, "**/build/test-results/*/"), recursive=True)):
    n = s = f = 0; skipped = []
    for x in glob.glob(task + "*.xml"):
        r = E.parse(x).getroot()
        n += int(r.get("tests", 0)); s += int(r.get("skipped", 0))
        f += int(r.get("failures", 0)) + int(r.get("errors", 0))
        skipped += [r.get("name", "").rsplit(".", 1)[-1] + "." + c.get("name") for c in r.iter("testcase") if c.find("skipped") is not None]
    rel = os.path.relpath(task, root)
    print(f"Tests {rel}: {n} run, {s} skipped, {f} failed" + (": skipped " + ", ".join(sorted(skipped)) if skipped else ""))
    if rel in want and (n - s <= 0 or f > 0): bad.append(rel)
for b in sorted(set(bad)): print(f"Tests {b}: no test ran there, or one failed")
sys.exit(1 if bad else 0)
PY
}

heading() {
    conf "$1"
    grep -m1 -oE "^## ${HEAD_RE}[[:space:]]*$" CHANGELOG.md | awk '{print $2}' || true
}

# the oldest first-parent commit with the heading (a heading removed and put back stays where it first came in);
# grep reads to the end: with -q it would close the pipe, and pipefail would take git's SIGPIPE for "not there"
commit() {
    local h=$1 re c
    re="^## ${h//./\\.}[[:space:]]*$"
    for c in $(git rev-list --first-parent --reverse HEAD); do
        if git show "$c:CHANGELOG.md" 2>/dev/null | grep -E "$re" >/dev/null; then
            echo "$c"
            return 0
        fi
    done
    die "no commit has '## $h' in CHANGELOG.md"
}

# the heading's part of CHANGELOG.md at that commit
section() {
    git show "$2:CHANGELOG.md" | awk -v h="## $1" '
        $0 ~ /^## / { if (on) { on = 0; done = 1 } else if (!done && $1 " " $2 == h) { on = 1; next } }
        on { print }' | sed -e '/./,$!d'
}

notes() {
    local t=$1 h=$2 c=$3
    conf "$t"
    local port=""
    [[ -n "$PORT" ]] && port=" The port doesn't cover every feature of the 26.2 version yet."
    echo "**Alpha.** Build $h of NTM Reimagined Arms for $MC.$port Expect bugs; back up your world."
    echo
    echo "### Requirements"
    cat "$HERE/requirements/$t.md"
    echo
    echo "### Changes"
    printf '%s\n' "$(section "$h" "$c")"
    echo
    echo "Source: [\`${c:0:7}\`]($REPO_URL/tree/$c) on branch \`$BRANCH\`. Full history: [CHANGELOG.md]($REPO_URL/blob/$BRANCH/CHANGELOG.md)"
}

summary() { echo "$*"; [[ -n "${GITHUB_STEP_SUMMARY:-}" ]] && echo "$*" >> "$GITHUB_STEP_SUMMARY"; return 0; }

ci() {
    local branch=${GITHUB_REF_NAME:?} ts t
    ts=$(target "$branch")
    [[ -n "$ts" ]] || { summary "Branch $branch has no build."; return 0; }
    for t in $ts; do release "$branch" "$t"; done
}

# one target of the branch: build it, and release its heading if that is new
release() {
    local branch=$1 t=$2 root=${GITHUB_WORKSPACE:-$PWD} out=${RUNNER_TEMP:-/tmp}/ntm-arms
    conf "$t"
    mkdir -p "$out/jar"

    deps "$t" "$root"
    local jar; jar=$(build "$t" "$root")
    cp "$jar" "$out/jar/"
    summary "Built $(basename "$jar") ($t) from ${GITHUB_SHA:0:7}."

    local h; h=$(heading "$t")
    [[ -n "$h" ]] || { summary "No release heading ($HEAD_RE) in CHANGELOG.md: nothing to release."; return 0; }
    local num=${h#X}; num=${num%%.*}
    (( num >= SINCE )) || { summary "$t is released from X$SINCE on (release.sh, SINCE), $h is not: nothing to release."; return 0; }
    local tag=$h$SUFFIX
    # a ci/ branch: what would be released, or a test release under ci-test- that is deleted after
    local mode=release
    if [[ "$branch" != "$BRANCH" ]]; then
        if [[ "${TEST_RELEASE:-false}" == true ]]; then mode=test; tag=ci-test-$tag; else mode=dry; fi
    fi
    if git ls-remote --exit-code --tags origin "refs/tags/$tag" >/dev/null; then
        summary "$tag is released already."
        return 0
    fi

    local c; c=$(commit "$h")
    local rel=$jar
    if [[ "$c" != "$(git rev-parse HEAD)" ]]; then
        # the heading came in an earlier commit: that commit is the release
        local tree="$out/release-tree-$t"
        git worktree add --detach "$tree" "$c" >&2
        deps "$t" "$tree"
        rel=$(build "$t" "$tree")
    fi
    [[ "$(basename "$rel")" == "reimagined-arms-$h$SUFFIX.jar" ]] ||
        die "CHANGELOG.md says $h at ${c:0:7}, but the build there is $(basename "$rel"): no release"

    notes "$t" "$h" "$c" > "$out/notes.md"
    local title="$h alpha ($TITLE)"
    if [[ "$mode" == dry ]]; then
        summary "Dry run: would release $tag from ${c:0:7}: \"$title\", $(basename "$rel")."
        cat "$out/notes.md"
        [[ -n "${GITHUB_STEP_SUMMARY:-}" ]] && { echo; cat "$out/notes.md"; } >> "$GITHUB_STEP_SUMMARY"
        return 0
    fi
    if ! gh release create "$tag" "$rel" --target "$c" --title "$title" --notes-file "$out/notes.md" --prerelease; then
        # another run made it meanwhile: that is a release, not a failure
        git ls-remote --exit-code --tags origin "refs/tags/$tag" >/dev/null || die "could not release $tag"
        summary "$tag was released by another run meanwhile."
        return 0
    fi
    summary "Released $tag from ${c:0:7}${mode/release/}."
}

cmd=${1:-}; shift || true
case "$cmd" in
    target) target "$@" ;;
    deps) deps "$@" ;;
    build) build "$@" ;;
    heading) heading "$@" ;;
    commit) commit "$@" ;;
    notes) notes "$@" ;;
    ci) ci ;;
    *) sed -n '2,12p' "$0"; exit 2 ;;
esac
