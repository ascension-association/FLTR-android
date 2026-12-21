#!/bin/sh
# Builds fltr-away, the app's way to its appliance away from home, as
# libfltraway.so for arm64 phones, into the jniLibs directory given as $1.
# It's plain Go (no cgo, no NDK): FLTR-appliance's cmd/fltr-away at the
# commit in tools/appliance.version. FLTR_APPLIANCE_DIR builds from a local
# checkout instead, for trying changes before they're pushed.
set -eu
out="$1/arm64-v8a"
here=$(cd "$(dirname "$0")" && pwd)
mkdir -p "$out"
export GOOS=android GOARCH=arm64 CGO_ENABLED=0 GOTOOLCHAIN="${GOTOOLCHAIN:-auto}"
if [ -n "${FLTR_APPLIANCE_DIR:-}" ]; then
	cd "$FLTR_APPLIANCE_DIR"
	go build -trimpath -ldflags="-s -w -checklinkname=0" -o "$out/libfltraway.so" ./cmd/fltr-away
	exit 0
fi
commit=$(tr -d '[:space:]' < "$here/appliance.version")
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT
cd "$work"
go mod init fltr-away-build >/dev/null 2>&1
if ! log=$(GOFLAGS=-mod=mod go get "github.com/ascension-association/FLTR-appliance@$commit" 2>&1); then
	echo "$log" >&2
	exit 1
fi
GOFLAGS=-mod=mod go build -trimpath -ldflags="-s -w -checklinkname=0" -o "$out/libfltraway.so" github.com/ascension-association/FLTR-appliance/cmd/fltr-away
