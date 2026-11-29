# shellcheck shell=bash
# Copy of the 8bit-industries shared script box.sh; change the source and copy it again.
# The 8bit industries heading of a scan's log, and its result box. Sourced by
# each scan-* action's Prepare step, which draws the heading, and by
# report-scan.sh, which draws the result box.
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

# inputs <name> <value> [<name> <value> ...]: what a scan was called with,
# printed under its heading, one input per line. A value of several lines
# (a list of paths) continues under its first line. Never pass a secret.
inputs() {
  local width=0 i name value line lead
  for ((i = 1; i <= $#; i += 2)); do
    name=${!i}
    if [ "${#name}" -gt "$width" ]; then width=${#name}; fi
  done
  while [ "$#" -ge 2 ]; do
    name=$1 value=$2
    shift 2
    lead=$name
    while IFS= read -r line; do
      printf '  %-*s  %s\n' "$width" "$lead" "$line"
      lead=""
    done <<< "$value"
  done
}
