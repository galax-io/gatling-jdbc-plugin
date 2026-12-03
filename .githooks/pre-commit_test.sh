#!/usr/bin/env bash
#
# pre-commit_test.sh — tests for what pre-commit does with an unformatted file of a commit.
#
# Hermetic: a repository in a temp directory, and stubs of shfmt and sbt (its scalafmt commands) whose rules are
# "no two spaces in a row" and "SYNTAX cannot be read". No network, no real formatter.
# The hook runs as git runs it, through `git commit` with core.hooksPath.

set -uo pipefail

here="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
tmp="$(mktemp -d)"
trap 'rm -rf "$tmp"' EXIT

pass=0
fail=0
check() {
  if [ "$2" = "$3" ]; then
    printf '  ✓ %s\n' "$1"
    pass=$((pass + 1))
  else
    printf '  ✗ %s\n     expected [%s], got [%s]\n' "$1" "$3" "$2"
    fail=$((fail + 1))
  fi
}

mkdir -p "$tmp/bin" "$tmp/repo/.githooks" "$tmp/repo/src" "$tmp/repo/sub"
export SBT_LOG="$tmp/sbt.log"
# shfmt -i 2 -ci [-w] <file>: prints the formatted file, or writes it; a file that says SYNTAX cannot be read
cat >"$tmp/bin/shfmt" <<'STUB'
#!/usr/bin/env bash
file="${!#}"
grep -q SYNTAX "$file" && exit 2
out="$(sed 's/  */ /g' "$file")"
case " $* " in *' -w '*) printf '%s\n' "$out" >"$file" ;; *) printf '%s\n' "$out" ;; esac
STUB
# sbt -batch <commands>, run in a build's directory; every call is logged as <directory>|<commands>.
# scalafmtOnly <files>: formats the named files, and fails on a file that says SYNTAX.
# scalafmtAll: formats every file of the build (the hook must never run it).
# scalafmtCheckAll: fails while a .scala or .sbt file of the build, not of a nested build, has two spaces in a row.
cat >"$tmp/bin/sbt" <<'STUB'
#!/usr/bin/env bash
# As sbt 2 without --server: its thin client reads several commands as one, and fails.
server=0
args=()
for a in "$@"; do
  case "$a" in
    --server) server=1 ;;
    *) args+=("$a") ;;
  esac
done
set -- ${args[@]+"${args[@]}"}
if [ "$server" = 0 ] && [ "$1" = -batch ] && [ "$#" -gt 2 ]; then exit 1; fi
echo "$PWD|$*" >>"$SBT_LOG"
shift
read -ra words <<<"$*"
case "${words[0]}" in
  scalafmtOnly)
    for f in "${words[@]:1}"; do
      grep -q SYNTAX "$f" && exit 1
      out="$(sed 's/  */ /g' "$f")"
      printf '%s\n' "$out" >"$f"
    done ;;
  scalafmtAll)
    while IFS= read -r f; do
      out="$(sed 's/  */ /g' "$f")"
      printf '%s\n' "$out" >"$f"
    done < <(find . \( -path ./.git -o -path ./sub \) -prune -o \( -name '*.scala' -o -name '*.sbt' \) -print) ;;
  scalafmtCheckAll)
    bad=$(find . \( -path ./.git -o -path ./sub \) -prune -o \( -name '*.scala' -o -name '*.sbt' \) -print |
      while IFS= read -r f; do grep -q '  ' "$f" && echo "$f"; done)
    [ -z "$bad" ] ;;
esac
STUB
chmod +x "$tmp/bin/shfmt" "$tmp/bin/sbt"
cp "$here/pre-commit" "$here/format-check" "$tmp/repo/.githooks/"
chmod +x "$tmp/repo/.githooks/"*
export PATH="$tmp/bin:$PATH" GIT_CONFIG_GLOBAL=/dev/null GIT_CONFIG_SYSTEM=/dev/null
cd "$tmp/repo" || exit 1
git init -q
git config user.email t@t
git config user.name t
printf 'one two\n' >kept.sh
printf 'name := "x"\n' >build.sbt
printf 'version = 3.11.5\n' >.scalafmt.conf
printf 'val a = 1\n' >src/Main.scala
printf 'name := "sub"\n' >sub/build.sbt
printf 'version = 3.11.5\n' >sub/.scalafmt.conf
printf 'val n = 1\n' >sub/Nested.scala
git add kept.sh build.sbt .scalafmt.conf src/Main.scala sub/build.sbt sub/.scalafmt.conf sub/Nested.scala
git commit -qm base
git config core.hooksPath .githooks

commit() { # <git commit args...> -> exit code in $rc, output in $tmp/out
  rc=0
  git commit -qm c "$@" >"$tmp/out" 2>&1 || rc=$?
}
reset() {
  git reset -q --hard
  git clean -fdq -e .githooks
}
tracked_changes() { git status --short --untracked-files=no | tr -d '\n'; }

echo "pre-commit:"

echo " shell:"
printf 'a   b\n' >bad.sh
printf 'c   d\n' >'bad one.sh'
git add bad.sh 'bad one.sh'
commit
check "unformatted files: committed" "$rc" 0
check "unformatted shell: formatted in the commit" "$(git show HEAD:bad.sh 2>/dev/null)" 'a b'
check "unformatted shell, a space in its name: formatted in the commit" "$(git show 'HEAD:bad one.sh' 2>/dev/null)" 'c d'
check "unformatted files: the working copy is the commit" "$(tracked_changes)" ""
check "unformatted files: said" "$(grep -c 'bad.sh' "$tmp/out")" 1
reset

printf 'x y\n' >good.sh
git add good.sh
commit
check "formatted file: committed" "$rc" 0
check "formatted file: nothing said" "$(cat "$tmp/out")" ""
reset

printf 'p   q\n' >part.sh
git add part.sh
printf 'p   q\nnot staged\n' >part.sh
commit
check "unformatted file staged in part: refused" "$rc" 1
check "unformatted file staged in part: named" "$(grep -c 'part.sh' "$tmp/out")" 1
check "unformatted file staged in part: the index is untouched" "$(git show :part.sh)" 'p   q'
check "unformatted file staged in part: the working copy is untouched" "$(cat part.sh)" "$(printf 'p   q\nnot staged')"
reset

printf 'p q\n' >part-good.sh
git add part-good.sh
printf 'p q\nnot   staged\n' >part-good.sh
commit
check "formatted file staged in part: committed as staged" "$rc:$(git show HEAD:part-good.sh 2>/dev/null)" '0:p q'
reset

printf 'one   three\n' >kept.sh
commit -a
check "commit -a: formatted in the commit" "$rc:$(git show HEAD:kept.sh)" '0:one three'
check "commit -a: the index and the working copy are the commit" "$(tracked_changes)" ""
reset

# `git commit <path>` commits from an index of its own: what the hook adds there never reaches the repository's index.
printf 'one   four\n' >kept.sh
commit kept.sh
check "commit <path> of an unformatted file: refused" "$rc" 1
check "commit <path> of an unformatted file: the working copy is untouched" "$(cat kept.sh)" 'one   four'
reset

printf 'SYNTAX   x\n' >broken.sh
git add broken.sh
commit
check "shell file the formatter cannot read: refused" "$rc" 1
reset

printf 'a   b\n' >only.sh
git add only.sh
rc=0
bash .githooks/format-check --all >/dev/null 2>&1 || rc=$?
check "format-check --all, as CI runs it: refuses" "$rc" 1
check "format-check --all, as CI runs it: changes nothing" "$(cat only.sh)" 'a   b'
reset

echo " scala:"
printf 'val  b = 2\n' >src/Main.scala
printf 'name  :=  "y"\n' >build.sbt
git add src/Main.scala build.sbt
: >"$SBT_LOG"
commit
check "unformatted Scala and sbt: committed" "$rc" 0
check "unformatted Scala: formatted in the commit" "$(git show HEAD:src/Main.scala)" 'val b = 2'
check "unformatted sbt: formatted in the commit" "$(git show HEAD:build.sbt)" 'name := "y"'
check "unformatted Scala and sbt: the working copy is the commit" "$(tracked_changes)" ""
check "unformatted Scala and sbt: one scalafmtOnly, naming both files" \
  "$(grep -c 'scalafmtOnly /[^ ]*/build.sbt /[^ ]*/src/Main.scala$' "$SBT_LOG")" 1
check "unformatted Scala and sbt: scalafmtAll never run" "$(grep -c 'scalafmtAll' "$SBT_LOG")" 0
reset

printf 'val  c = 3\n' >src/Main.scala
git add src/Main.scala
printf 'val  c = 3\nval e = 5\n' >src/Main.scala
commit
check "Scala staged in part: refused" "$rc" 1
check "Scala staged in part: named" "$(grep -c 'Main.scala' "$tmp/out")" 1
check "Scala staged in part: the index is untouched" "$(git show :src/Main.scala)" 'val  c = 3'
check "Scala staged in part: the working copy is untouched" "$(cat src/Main.scala)" "$(printf 'val  c = 3\nval e = 5')"
reset

printf 'val  f = 6\n' >src/Main.scala
commit -a
check "Scala, commit -a: formatted in the commit" "$rc:$(git show HEAD:src/Main.scala)" '0:val f = 6'
check "Scala, commit -a: the index and the working copy are the commit" "$(tracked_changes)" ""
reset

printf 'val  g = 7\n' >src/Main.scala
commit src/Main.scala
check "Scala, commit <path>: refused" "$rc" 1
check "Scala, commit <path>: the working copy is untouched" "$(cat src/Main.scala)" 'val  g = 7'
reset

printf 'SYNTAX  x\n' >src/Broken.scala
git add src/Broken.scala
commit
check "Scala file the formatter cannot read: refused" "$rc" 1
check "Scala file the formatter cannot read: the working copy is untouched" "$(cat src/Broken.scala)" 'SYNTAX  x'
reset

printf 'val  n = 2\n' >sub/Nested.scala
git add sub/Nested.scala
: >"$SBT_LOG"
commit
check "nested build: committed" "$rc" 0
check "nested build: its file formatted" "$(git show HEAD:sub/Nested.scala)" 'val n = 2'
check "nested build: only one scalafmtOnly ran" "$(grep -c 'scalafmtOnly' "$SBT_LOG")" 1
check "nested build: the nested build ran it, in its own directory" "$(grep -c '/sub|-batch scalafmtOnly' "$SBT_LOG")" 1
reset

printf 'val h = 8\n' >src/Main.scala
git add src/Main.scala
commit
check "formatted Scala: committed" "$rc" 0
check "formatted Scala: nothing said" "$(cat "$tmp/out")" ""
reset

echo "pre-commit: $pass passed, $fail failed"
[ "$fail" = 0 ]
