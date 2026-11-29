# shellcheck shell=bash
# Copy of the 8bit-industries shared script box.sh; change the source and copy it again.
# The 8bit industries heading of an action's log, and its result box.
# Sourced by each scan-* and lint-* action's Prepare step, which draws the
# heading, by report-scan.sh, which draws the result box, and by the detect-changes
# and security-gate actions, which draw both.
#
# box <line> <line> <line> [<line> ...]: the box, sized to its longest line,
# the logo on the left and vertically centred beside the lines.
#
# The logo is five pixel rows of five, drawn two pixel rows to a line of
# text with half blocks (▀ ▄ █), so it can sit half a line lower: centred
# to within half a pixel whatever the number of lines. Three lines draw it
# at the top, as  █▀█ / ██▀██ / ▀▀▀▀▀.
box() {
  local pixels=(01110 01010 11111 11011 11111)
  local rows=$(($# > 3 ? $# : 3)) width=0 line rule i pad len mark
  local offset top bottom x t b
  for line in "$@"; do
    if [ "${#line}" -gt "$width" ]; then width=${#line}; fi
  done
  # Blank pixel rows above the logo: half of what the lines leave over.
  offset=$(((rows * 2 - ${#pixels[@]}) / 2))
  printf -v rule '%*s' $((width + 11)) ''
  printf '╭%s╮\n' "${rule// /─}"
  for ((i = 0; i < rows; i++)); do
    top=$((i * 2 - offset)) bottom=$((i * 2 + 1 - offset)) mark=""
    for ((x = 0; x < 5; x++)); do
      t=0 b=0
      if [ "$top" -ge 0 ] && [ "$top" -lt "${#pixels[@]}" ]; then t=${pixels[top]:x:1}; fi
      if [ "$bottom" -ge 0 ] && [ "$bottom" -lt "${#pixels[@]}" ]; then b=${pixels[bottom]:x:1}; fi
      case "$t$b" in
        11) mark+="█" ;;
        10) mark+="▀" ;;
        01) mark+="▄" ;;
        *) mark+=" " ;;
      esac
    done
    line="${*:i+1:1}"
    len=${#line}
    pad=$((width - len))
    printf '│  %s  %s%*s  │\n' "$mark" "$line" "$pad" ''
  done
  printf '╰%s╯\n' "${rule// /─}"
}

# inputs <name> <value> [<name> <value> ...]: what a scan or lint was called
# with, under a `parameters:` heading, one per line: every input of its
# action.yml. A value of several lines (a list of paths) continues under its
# first line. Never pass a secret: name whose it is instead.
inputs() {
  printf '  parameters:\n'
  pairs "$@"
}

# info <name> <value> [<name> <value> ...]: what the run found or derived
# rather than was given (an event, a branch, a config file), after a blank
# line under an `info:` heading. Never pass a secret.
info() {
  printf '\n  info:\n'
  pairs "$@"
}

# A value in either list may carry a mark, set beside its first line and
# aligned with the other marks of the list: `(default)`, `(org default)`.
# mark, mark_default and mark_config make such a value.

# mark <value> <mark>: the value, carrying the mark.
mark() { printf '%s\x1f%s' "$1" "$2"; }

# mark_default <value> <default>: the value, marked `(default)` when it is
# the default. A caller that passes the default itself is marked too: an
# action cannot tell who chose a value.
mark_default() {
  if [ "$1" = "$2" ]; then mark "$1" "(default)"; else printf '%s' "$1"; fi
}

# mark_config <file>: the configuration a scan or lint reads, as
# .github/configs/<file>, marked `(repository's own)` when the checkout has
# that file and `(org default)` when it has not. The same test by which the
# scan or lint step picks the file, so the heading and the step agree.
#
# In a Copy the default itself is in the checkout, put there by
# copy-job-templates.sh under the header it also knows its copies by: a file
# that opens with that header is the org default still.
mark_config() {
  if own_config "$1"; then
    mark ".github/configs/$1" "(repository's own)"
  else
    mark ".github/configs/$1" "(org default)"
  fi
}

# own_config <file>: whether the checkout has its own .github/configs/<file>,
# not the org default copied there. The test behind mark_config, which a
# Prepare step that chooses the file for its lint also uses, so the heading
# and the lint agree.
own_config() {
  local file=".github/configs/$1"
  [ -f "$file" ] && ! head -n 1 "$file" | grep -qF '# Copy of the 8bit-industries default configuration'
}

# pairs <name> <value> ...: the names aligned, each value beside its name,
# and the marks aligned after the longest first line that carries one.
pairs() {
  local separator=$'\x1f' width=0 wide=0 i name value note line lead first len pad
  for ((i = 1; i < $#; i += 2)); do
    name=${!i}
    if [ "${#name}" -gt "$width" ]; then width=${#name}; fi
    value=$((i + 1))
    value=${!value}
    case "$value" in
      *"$separator"*)
        first=${value%"$separator"*}
        first=${first%%$'\n'*}
        if [ "${#first}" -gt "$wide" ]; then wide=${#first}; fi
        ;;
    esac
  done
  while [ "$#" -ge 2 ]; do
    name=$1 value=$2 note=""
    shift 2
    case "$value" in
      *"$separator"*) note=${value##*"$separator"} value=${value%"$separator"*} ;;
    esac
    lead=$name
    while IFS= read -r line; do
      if [ -n "$note" ]; then
        # Padded by hand: ${#…} counts characters, printf's width counts bytes.
        len=${#line}
        pad=$((wide - len))
        printf '    %-*s  %s%*s  %s\n' "$width" "$lead" "$line" "$pad" '' "$note"
        note=""
      else
        printf '    %-*s  %s\n' "$width" "$lead" "$line"
      fi
      lead=""
    done <<< "$value"
  done
}
