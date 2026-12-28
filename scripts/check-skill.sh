#!/usr/bin/env bash
# Keeps the agent skill installable on its own (`npx skills add` copies only its directory), small, and the one home of
# the facts and examples the docs link to.
set -euo pipefail
export LC_ALL=C
cd "$(dirname "$0")/.."

skill=skills/keycloak-test-framework-extensions
failed=0
fail() { echo "check-skill: $*" >&2; failed=1; }

repository=https://github.com/wadahiro/keycloak-test-framework-extensions/blob/main/
links() { grep -o '](\([^)]*\))' "$1" | sed 's/^](//; s/)$//; s/#.*//' | grep -v '^$' || true; }

for file in "$skill"/SKILL.md "$skill"/references/*.md; do
    while IFS= read -r link; do
        case "$link" in
            http:* | https:*) ;;
            *)
                [ -e "$(dirname "$file")/$link" ] || fail "$file: broken link $link"
                case "$file:$link" in */SKILL.md:../* | *:../../*) fail "$file: $link leaves the skill directory, which is installed alone" ;; esac
                ;;
        esac
    done < <(links "$file")
    longest=$(awk '!/^description: / { if (length($0) > n) n = length($0) } END { print n + 0 }' "$file")
    [ "$longest" -le 500 ] || fail "$file: a line of $longest bytes (at most 500)"
done

size=$(wc -c < "$skill/SKILL.md")
[ "$size" -le 5000 ] || fail "SKILL.md is $size bytes (at most 5000); move detail into a reference"
for file in "$skill"/references/*.md; do
    size=$(wc -c < "$file")
    [ "$size" -le 10000 ] || fail "$file is $size bytes (at most 10000); split it"
    grep -q "](references/$(basename "$file"))" "$skill/SKILL.md" || fail "$file is not routed from SKILL.md"
done

# The skill is installed alone: it must not send its reader to the repository's files.
grep -q -F "$repository" "$skill"/SKILL.md "$skill"/references/*.md && fail "the skill links to files in the repository"

for asset in "$skill"/assets/*; do
    grep -q "](../assets/$(basename "$asset"))" "$skill"/references/*.md || fail "$asset is not linked from a reference"
done

# Docs link into the skill instead of repeating it. Those links, and every link to a heading, must resolve.
anchors() { sed -n 's/^##* //p' "$1" | tr 'A-Z' 'a-z' | tr -cd 'a-z0-9 \n-' | tr ' ' '-'; }
for doc in README.md docs/*.md "$skill"/SKILL.md "$skill"/references/*.md; do
    while IFS= read -r link; do
        path=${link%%#*}
        target=$doc
        [ -z "$path" ] || target="$(dirname "$doc")/$path"
        if [ ! -e "$target" ]; then
            fail "$doc: broken link $link"
        elif [ "$link" != "${link#*#}" ] && [ "${target%.md}" != "$target" ] && ! anchors "$target" | grep -q -x -F "${link#*#}"; then
            fail "$doc: no heading for $link"
        fi
    done < <(grep -o '](\([^)]*\))' "$doc" | sed 's/^](//; s/)$//' | grep -v -e '^$' -e '^[a-z]*:' || true)
done

grep -l -F '| Keycloak | Server JDK |' README.md docs/*.md >/dev/null && fail "the version table belongs in $skill/references/setup.md only"

exit "$failed"
