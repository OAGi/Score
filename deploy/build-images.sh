#!/usr/bin/env bash
# Build the three connectCenter images at the given version (default: score-http/VERSION).
# Wraps each module's own docker/build.sh, which already tag oagi1docker/srt-*:<version>.
# The selected images are built in parallel.
#
# Prereqs (checked by the underlying build.sh scripts):
#   - docker running; the fleet is linux/amd64, so a local build defaults to that platform
#     (emulated, slow but correct, on Apple Silicon)
#   - score-web: Node 22 (via nvm) + prebuilt docs at docs/user_guide/_build/html
#   - score-http: Maven wrapper + mariadb JDBC driver in ~/.m2
#
# Usage: [IMAGES=web,http,repo] deploy/build-images.sh [version]   (IMAGES default: all three)
#
# Multi-architecture: PUSH_IMAGE=1 builds linux/amd64 + linux/arm64 and pushes the manifest list
# straight to Docker Hub (a local image holds one platform only); push-images.sh then sees the tags
# are already published. IMAGE_PLATFORMS overrides the platform list (see docker/buildx.sh).
set -euo pipefail
# shellcheck source=deploy/config.sh
source "$(CDPATH= cd -- "$(dirname -- "$0")" && pwd)/config.sh"

VERSION="${1:-$(default_version)}"
if [ "${PUSH_IMAGE:-0}" = 1 ] || [ "${PUSH_IMAGE:-0}" = true ]; then
  export IMAGE_PLATFORMS="${IMAGE_PLATFORMS:-linux/amd64,linux/arm64}"
else
  export IMAGE_PLATFORMS="${IMAGE_PLATFORMS:-${DOCKER_DEFAULT_PLATFORM:-linux/amd64}}"
fi

command -v docker >/dev/null 2>&1 || die "docker not found."
docker info >/dev/null 2>&1 || die "docker daemon not reachable (is Docker Desktop running?)."

log "Building images for $VERSION (platforms $IMAGE_PLATFORMS)"

normalize_images
log "Selected images: $IMAGES"
# Each module's build.sh takes its tag from its OWN VERSION file (the CLI arg is only a fallback),
# so a build at a different tag would silently produce the wrong tag. Refuse instead.
check_module_version() { # <image> <module-dir>
  local mv; mv="$(tr -d '[:space:]' < "$REPO_ROOT/$2/VERSION")"
  [ "$mv" = "$(tag_for "$1" "$VERSION")" ] || die "$2/VERSION is '$mv' but requested tag for $1 is '$(tag_for "$1" "$VERSION")'. A build always uses the module VERSION; to deploy an existing tag use --no-build, or bump VERSION first."
}
has_image repo && check_module_version repo score-repo
has_image http && check_module_version http score-http
has_image web  && check_module_version web  score-web

# A PUSH_IMAGE=1 build publishes the multi-arch manifest itself and leaves no local image. A stale
# single-platform local image under the same tag would otherwise be pushed by push-images.sh over
# that manifest, so drop it first and always build fresh.
if [ "${PUSH_IMAGE:-0}" = 1 ] || [ "${PUSH_IMAGE:-0}" = true ]; then
  for sel in repo http web; do
    has_image "$sel" || continue
    case "$sel" in repo) base="$IMAGE_REPO" ;; http) base="$IMAGE_HTTP" ;; web) base="$IMAGE_WEB" ;; esac
    ref="$base:$(tag_for "$sel" "$VERSION")"
    if docker image inspect "$ref" >/dev/null 2>&1; then
      log "removing stale local image $ref (multi-arch build will be pushed directly)"
      docker rmi "$ref" >/dev/null
    fi
  done
fi

# Build the selected images in parallel (each module builds in its own directory; only the shared
# buildx builder is common, so create it once up front to avoid a creation race). Output of each
# build is prefixed with its image name; the script fails if any build fails.
case "$IMAGE_PLATFORMS" in
  *,*)
    builder="${BUILDX_BUILDER:-score-multiarch}"
    docker buildx inspect "$builder" >/dev/null 2>&1 \
      || docker buildx create --name "$builder" --driver docker-container >/dev/null ;;
esac

pids=(); names=()
build_async() { # <selector> <label> <module-dir>
  has_image "$1" || return 0
  log "starting $2 build"
  ( sh "$REPO_ROOT/$3/docker/build.sh" "$(tag_for "$1" "$VERSION")" 2>&1 | sed -u "s/^/[$2] /" \
      && [ "${PIPESTATUS[0]}" -eq 0 ] ) &
  pids+=($!); names+=("$2")
}
build_async repo srt-repo         score-repo
build_async http srt-http-gateway score-http
build_async web  srt-web          score-web

failed=0
for i in "${!pids[@]}"; do
  if wait "${pids[$i]}"; then log "${names[$i]} build OK"; else log "${names[$i]} build FAILED"; failed=1; fi
done
[ "$failed" = 0 ] || die "one or more image builds failed (see prefixed output above)."

log "Built:"
for sel in repo http web; do
  has_image "$sel" || continue
  case "$sel" in repo) base="$IMAGE_REPO" ;; http) base="$IMAGE_HTTP" ;; web) base="$IMAGE_WEB" ;; esac
  docker images --format '  {{.Repository}}:{{.Tag}}\t{{.ID}}\t{{.Size}}' "$base:$(tag_for "$sel" "$VERSION")"
done
