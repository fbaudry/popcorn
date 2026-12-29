#!/usr/bin/env bash
set -euo pipefail

if (( $# < 1 || $# > 2 )); then
  echo "Usage: $0 <build-commit-sha> [published-tag]" >&2
  exit 2
fi

head=$(git rev-parse --verify HEAD)
changes=$(git status --porcelain --untracked-files=normal)
if [[ -n "$changes" || "$head" != "$1" ]]; then
  echo "Release blocked. Use a clean checkout of the exact build commit." >&2
  exit 1
fi

# Read the public repository directly. A local origin/main can be stale.
refs=(refs/heads/main)
if (( $# == 2 )); then
  git check-ref-format "refs/tags/$2"
  refs+=("refs/tags/$2" "refs/tags/$2^{}")
fi
remote_refs=$(git ls-remote https://github.com/fbaudry/popcorn.git "${refs[@]}")
main='' tag='' peeled=''
while read -r sha ref; do
  case "$ref" in
    refs/heads/main) main=$sha ;;
    "refs/tags/${2-}") tag=$sha ;;
    "refs/tags/${2-}^{}") peeled=$sha ;;
  esac
done <<< "$remote_refs"

if [[ "$main" != "$head" ]]; then
  echo "Release blocked. The build commit must be the current tip of fbaudry/popcorn main." >&2
  exit 1
fi
if (( $# == 2 )) && [[ "${peeled:-$tag}" != "$head" ]]; then
  echo "Release blocked. The remote tag is missing or points to a different commit." >&2
  exit 1
fi
echo "Verified fbaudry/popcorn main at $head${2:+ and tag $2}"
