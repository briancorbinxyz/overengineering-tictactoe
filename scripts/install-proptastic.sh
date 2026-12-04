#!/bin/sh
# Installs proptastic, the property-testing library the tests use, into the local Maven
# repository, where the build's mavenLocal() finds it. proptastic isn't on Maven Central yet, so
# it is built from source at a pinned commit: its version string (0.1.0) doesn't change between
# commits, but what a seeded run draws can, so the commit is the real version. CI runs this too,
# and caches the result on the commit.
#
#   scripts/install-proptastic.sh               into ~/.m2/repository
#   scripts/install-proptastic.sh <repository>  into that directory instead; then build with
#                                               ./gradlew -Dmaven.repo.local=<repository> ...
#
# Needs git and a JDK to run Gradle; proptastic's build fetches the JDKs it compiles with.

set -eu

# proptastic/proptastic main, 4 Dec 2026. Move it on purpose, in its own commit.
PROPTASTIC_COMMIT=a59b0d3142ac873dd392bbe05618e9419a70f49f

if [ "${1:-}" = "--commit" ]; then
  echo "$PROPTASTIC_COMMIT"
  exit 0
fi

checkout=$(mktemp -d)
trap 'rm -rf "$checkout"' EXIT
git -C "$checkout" init --quiet
git -C "$checkout" fetch --quiet --depth 1 https://github.com/proptastic/proptastic.git \
  "$PROPTASTIC_COMMIT"
git -C "$checkout" checkout --quiet FETCH_HEAD
sh "$checkout/scripts/install.sh" "$@"
