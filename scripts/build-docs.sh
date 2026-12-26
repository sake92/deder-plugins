#!/usr/bin/env bash
set -euo pipefail

echo "=== Cleaning previous output ==="
rm -rf docs/static/config

echo "=== Auto-discovering plugins ==="
shopt -s nullglob
PLUGINS=()
# the schemas are in */pkl/ since 0.9.0 (Pkl packages), in */resources/ before
for pkl_file in */pkl/*Plugin.pkl */resources/*Plugin.pkl; do
  plugin_name=$(echo "$pkl_file" | cut -d/ -f1)
  PLUGINS+=("$plugin_name")
done

if [ ${#PLUGINS[@]} -eq 0 ]; then
  echo "Error: No plugins found (expected */pkl/*Plugin.pkl files)"
  exit 1
fi

echo "Found plugins: ${PLUGINS[*]}"

# Schemas of 0.8.0 and older, for Deder 0.27 and older, which imports them from URLs.
# Newer ones are Pkl packages: release.yml commits their metadata to docs/static/pkl/.
echo "=== Publishing versioned configs from git tags ==="
for tag in $(git tag --sort=-creatordate | grep -v 'early-access'); do
  echo "  Processing tag: $tag"
  for plugin in "${PLUGINS[@]}"; do
    mkdir -p "docs/static/config/$plugin/$tag"
    pkl_files=$(git ls-tree -r --name-only "$tag" -- "$plugin/resources" 2>/dev/null | grep 'Plugin\.pkl$' || true)
    if [ -n "$pkl_files" ]; then
      for pkl_file in $pkl_files; do
        git show "$tag:$pkl_file" > "docs/static/config/$plugin/$tag/$(basename "$pkl_file")"
        echo "    $plugin/$tag/$(basename "$pkl_file")"
      done
    fi
  done
done

echo "=== Building flatmark site ==="
# Use a non-hidden temp dir to work around flatmark's hidden-directory scanning bug
BUILD_DIR=$(mktemp -d)
trap 'rm -rf "$BUILD_DIR"' EXIT
rsync -a docs/ "$BUILD_DIR/" --exclude "_site" --exclude "superpowers" --exclude ".flatmark-cache"
# Also copy the theme cache so flatmark doesn't re-download themes
cp -a docs/.flatmark-cache "$BUILD_DIR/" 2>/dev/null || true
flatmark build -i "$BUILD_DIR"
rm -rf docs/_site
mv "$BUILD_DIR/_site" docs/_site
# Copy theme cache back (may have been updated)
rm -rf docs/.flatmark-cache
mv "$BUILD_DIR/.flatmark-cache" docs/.flatmark-cache 2>/dev/null || true

echo "=== Done ==="
echo "Site built to docs/_site/"
