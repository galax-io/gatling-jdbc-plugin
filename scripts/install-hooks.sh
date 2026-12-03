#!/usr/bin/env bash
#
# install-hooks.sh — enable this repo's shared pre-commit git hook, which formats the staged files as they are committed.
# Points core.hooksPath at the tracked .githooks/ dir. Idempotent; run once per clone.
set -euo pipefail

cd "$(git rev-parse --show-toplevel)"
chmod +x .githooks/pre-commit 2>/dev/null || true
git config core.hooksPath .githooks

echo "git hook enabled — core.hooksPath -> $(git config --get core.hooksPath)"
echo "  pre-commit: lefthook (formats the staged files; needs lefthook, ktlint, shfmt: brew install lefthook ktlint shfmt)"
echo "  bypass:     git commit --no-verify"
