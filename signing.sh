#!/usr/bin/env bash
#
# An 8bit walkthrough: takes a person through a procedure, one screen per
# stage. Based on Matt Pocock's wizard template (MIT):
# https://github.com/mattpocock/skills/tree/main/skills/engineering/wizard
#
# Everything above the "STEPS" marker is the walkthrough library, a verbatim
# copy of docs/agents/walkthrough/base.sh in the 8bit-industries/skills
# repository. Never edit it in a walkthrough: change it in skills, then copy
# it again into every walkthrough. Fetch the current one with:
#   gh api repos/8bit-industries/skills/contents/docs/agents/walkthrough/base.sh -H "Accept: application/vnd.github.raw"
# The script's own settings and stages go below the marker.

set -euo pipefail

# bash 4.4 or newer: before it, set -u treats an empty array as unset, and
# macOS's /bin/bash is 3.2. On a Mac, install a newer bash with Homebrew.
if (( BASH_VERSINFO[0] < 4 || (BASH_VERSINFO[0] == 4 && BASH_VERSINFO[1] < 4) )); then
  printf '❌ this needs bash 4.4 or newer, not %s: on macOS, brew install bash\n' "$BASH_VERSION" >&2
  exit 1
fi

# A UTF-8 locale, so ${#…} counts characters, not bytes, and the box and the
# lists measure emoji right. C.UTF-8 where the locale has none.
case "${LC_ALL:-${LC_CTYPE:-${LANG:-}}}" in
  *UTF-8* | *utf8* | *UTF8* | *utf-8*) ;;
  *) export LC_ALL=C.UTF-8 ;;
esac

# ── settings (each script sets these below the marker) ────────────────────
# Plain defaults, never read from the environment: an exported YES or
# ENV_FILE must not answer questions or pick the file values go to.
NAME="WALKTHROUGH"           # the box's title, in capitals: CLAUDE-RC INSTALLER
EMOJI="🧭"                    # before the title, and in --help
STAGES=()                     # "emoji|Title" for each stage this run shows
SCRIPT="install.sh"            # its file name, for --help
USAGE_ARGS=""                 # its arguments, for --help's first line: d|s|p
USAGE=""                      # what --help prints after the common flags
ENV_FILE="/dev/null"              # where ask and write_env keep values

# ── colours and messages ──────────────────────────────────────────────────
# Empty when the output is not a terminal, so logs stay plain.
if [[ -t 1 ]] && command -v tput >/dev/null 2>&1 && (( $(tput colors 2>/dev/null || echo 0) >= 8 )); then
  BOLD=$(tput bold) DIM=$(tput dim) RESET=$(tput sgr0)
  BLUE=$(tput setaf 4) GREEN=$(tput setaf 2)
  # A warning in bold amber (bold yellow without 256 colours), an error in
  # bold red.
  if (( "$(tput colors)" >= 256 )); then AMBER="$BOLD$(tput setaf 214)"; else AMBER="$BOLD$(tput setaf 3)"; fi
  ERROR=$BOLD$(tput setaf 1)
else
  BOLD="" DIM="" RESET="" BLUE="" GREEN="" AMBER="" ERROR=""
fi

step()  { printf '  %s•%s %s\n' "$BLUE" "$RESET" "$1"; }
note()  { printf '  %s%s%s\n' "$DIM" "$1" "$RESET"; }
done_() { printf '  %s✓ %s%s %s\n' "$GREEN" "$1" "$RESET" "${2:-}"; }
warn()  { printf '  %s⚠️  %s%s\n' "$AMBER" "$1" "$RESET"; }
# error goes to stderr, so it is in colour only when stderr is a terminal too.
error() { local c=""; if [[ -t 2 ]]; then c=$ERROR; fi; printf '  %s❌ %s%s\n' "$c" "$1" "${c:+$RESET}" >&2; }
tilde() { printf '%s' "${1/#$HOME/\~}"; }

# heading TEXT: a section of a screen, such as 🧭 Contents, in bold.
heading() { printf '\n  %s%s%s\n' "$BOLD" "$1" "$RESET"; }

# ── the 8bit box ──────────────────────────────────────────────────────────
# box, width_of, tool_start and tool_end are copied from 8bit-industries/actions,
# .github/scripts/box.sh, the box of every 8bit action's log: change them
# there and copy them again.

# box <line> <line> <line> [<line> ...]: the box, sized to its longest line,
# the logo on the left and vertically centred beside the lines, after a
# blank line that sets it apart from what came before.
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
    len=$(width_of "$line")
    if [ "$len" -gt "$width" ]; then width=$len; fi
  done
  # Blank pixel rows above the logo: half of what the lines leave over.
  offset=$(((rows * 2 - ${#pixels[@]}) / 2))
  printf -v rule '%*s' $((width + 11)) ''
  printf '\n╭%s╮\n' "${rule// /─}"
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
    len=$(width_of "$line")
    pad=$((width - len))
    # The cursor move only where the terminal reads escape codes (not
    # TERM=dumb), and the box fits it: on a narrower one its lines wrap, and
    # a border moved to its column would land on the wrapped row.
    if [ -t 1 ] && [ "${TERM:-dumb}" != dumb ] && { [ -z "${_box_cols:-}" ] || [ "$((width + 13))" -le "$_box_cols" ]; }; then
      # On a terminal the right border goes to its column by a cursor move
      # (CSI G), so it stays straight where the terminal draws an emoji
      # narrower or wider than width_of counts it. CSI K then clears the
      # rest of the row, so nothing left on the screen shows beside it.
      printf '│  %s  %s%*s  \e[%dG│\e[K\n' "$mark" "$line" "$pad" '' $((width + 13))
    else
      printf '│  %s  %s%*s  │\n' "$mark" "$line" "$pad" ''
    fi
  done
  printf '╰%s╯\n' "${rule// /─}"
}

# width_of <text>: how many columns the text takes in a terminal. An emoji
# (U+1F000 and up, such as the one before each title) takes two, as does a
# character a variation selector turns into one (⚙️); a zero-width joiner
# takes none, anything else one. An emoji drawn with a variation selector
# (🕵️ 🕸️ 🕹️ ⚙️) is two columns in most terminals but one in some: on a
# terminal box places its right border by column, so that one stays
# straight; in a log the line is a column short there.
width_of() {
  local text=$1 i code n=0 last=0
  for ((i = 0; i < ${#text}; i++)); do
    printf -v code '%d' "'${text:i:1}"
    if [ "$code" -ge 126976 ]; then
      n=$((n + 2)) last=2
    elif [ "$code" -eq 65039 ]; then
      # A variation selector draws the character before it as an emoji, two
      # columns wide (⚙️ is ⚙ with one).
      if [ "$last" -eq 1 ]; then n=$((n + 1)); fi
      last=0
    elif [ "$code" -eq 8205 ]; then
      last=0
    else
      n=$((n + 1)) last=1
    fi
  done
  printf '%s' "$n"
}

# tool_start <tool>: a line opening the tool's own output, after a blank
# line, as `── <tool> ───…`; tool_end: the line closing it. Both are as wide
# as rule_width, so the two frame what the tool printed. They fit a narrower
# terminal, so they don't wrap: its width from BOX_COLS (run-action.sh sets
# it, as a step's output is piped), else from tput when the output is the
# terminal. Never from /dev/tty: a background process that touches the
# terminal is stopped. In CI they stay 72.
rule_width=72
_box_cols=${BOX_COLS:-}
if [ -z "$_box_cols" ] && [ -t 1 ]; then _box_cols=$(tput cols 2>/dev/null || true); fi
# A whole number of up to four digits, read in base 10 (08 is no octal).
case "$_box_cols" in
  '' | *[!0-9]* | ?????*) _box_cols="" ;;
  *)
    _box_cols=$((10#$_box_cols))
    if [ "$((_box_cols - 2))" -lt "$rule_width" ]; then rule_width=$((_box_cols - 2)); fi
    if [ "$rule_width" -lt 20 ]; then rule_width=20; fi
    ;;
esac
tool_start() {
  local text="── $1 " rule width pad
  width=$(width_of "$text")
  # A title wider than the line gets no rule after it, rather than a wider one.
  pad=$((rule_width - width))
  if [ "$pad" -lt 0 ]; then pad=0; fi
  printf -v rule '%*s' "$pad" ''
  printf '\n%s%s\n' "$text" "${rule// /─}"
}
tool_end() {
  local rule
  printf -v rule '%*s' "$rule_width" ''
  printf '%s\n' "${rule// /─}"
}

# ── questions ─────────────────────────────────────────────────────────────
# Every question a walkthrough asks, in one look: a blue ❔. A script that is
# not a walkthrough may copy this section alone, from here to the end
# marker; it needs DIM, RESET, BLUE, GREEN, note, error and width_of.
#
# With --yes (YES=1) nothing waits: each question shows what it took.
#   confirm  no          want         yes
#   ask      the current value, or fails without one
#   choose_one  the first item       choose_many  the items ticked at start
YES=0 # set by --yes only, never from the environment

# _existing KEY: KEY's value in ENV_FILE, if any, with write_env's single
# quotes or a plain dotenv double-quoted value undone.
_existing() {
  [[ -f "${ENV_FILE:-}" ]] || return 1
  local line value sq="'\\''"; line=$(grep -E "^${1}=" "$ENV_FILE" | tail -n1) || return 1
  value="${line#*=}"
  if [[ "$value" == \'*\' ]]; then value="${value:1:${#value}-2}"; value="${value//"$sq"/\'}"
  elif [[ "$value" == \"*\" ]]; then
    value="${value:1:${#value}-2}"
    [[ "$value" == *[\\\$\"]* ]] && return 1   # escapes, $ or ": can't decode safely; ask again
  fi
  printf '%s' "$value"
}

# _took "question" "answer": a question --yes answered, and how.
_took() { printf '  %s❔ %s%s %s%s (--yes)%s\n' "$BLUE" "$1" "$RESET" "$DIM" "$2" "$RESET"; }

# confirm "question": yes or no, Enter means no. Succeeds on yes.
confirm() {
  local reply=""
  if (( YES )); then _took "$1 [y/N]" no; return 1; fi
  printf '  %s❔ %s [y/N]%s ' "$BLUE" "$1" "$RESET"
  read -r reply || true
  [[ "$reply" =~ ^[Yy] ]]
}

# want "question": yes or no, Enter means yes. Succeeds on yes.
want() {
  local reply=""
  if (( YES )); then _took "$1 [Y/n]" yes; return 0; fi
  printf '  %s❔ %s [Y/n]%s ' "$BLUE" "$1" "$RESET"
  read -r reply || true
  [[ ! "$reply" =~ ^[Nn] ]]
}

# ask KEY "question": a line of text into $KEY, edited with Readline. The
# value already in ENV_FILE is the default: Enter keeps it.
ask() {
  local key="$1" prompt="$2" current input s=$'\001' e=$'\002' p rc=0
  current=$(_existing "$key" || true)
  if (( YES )); then
    if [[ -z "$current" ]]; then error "${prompt%:}: none saved yet; run it without --yes"; return 1; fi
    _took "$prompt" "$current"; printf -v "$key" '%s' "$current"; return 0
  fi
  # Readline needs the colour codes wrapped in \001..\002 to place the cursor.
  p="  $s$BLUE$e❔ $prompt$s$RESET$e "
  [[ -n "$current" ]] && p+="$s$DIM${e}[Enter keeps current]$s$RESET$e "
  read -e -r -p "$p" input || rc=1
  if (( rc )) && [[ -z "$input" ]]; then return 1; fi
  [[ -z "$input" && -n "$current" ]] && input="$current"
  printf -v "$key" '%s' "$input"
}

# ask_secret KEY "question": as ask, but nothing shows as it is typed.
ask_secret() {
  local key="$1" prompt="$2" current input rc=0
  current=$(_existing "$key" || true)
  if (( YES )); then
    if [[ -z "$current" ]]; then error "${prompt%:}: none saved yet; run it without --yes"; return 1; fi
    _took "$prompt" "kept"; printf -v "$key" '%s' "$current"; return 0
  fi
  printf '  %s❔ %s%s ' "$BLUE" "$prompt" "$RESET"
  [[ -n "$current" ]] && printf '%s[Enter keeps current]%s ' "$DIM" "$RESET"
  read -rs input || rc=1
  printf '\n'
  if (( rc )) && [[ -z "$input" ]]; then return 1; fi
  [[ -z "$input" && -n "$current" ]] && input="$current"
  printf -v "$key" '%s' "$input"
}

# The lists: drawn in place, read from the keyboard. ↑↓ (or k j) move, space
# ticks, a ticks all or none, Enter goes on, q cancels.
PICKED=()     # choose_many: the ticked labels, in list order
LEFT_OUT=()   # choose_many: the others
PICKED_ONE="" # choose_one: the label picked

# A list hides the cursor and turns off line wrap: both come back however
# the script ends.
# A script that sets an EXIT trap of its own calls _restore from it.
_restore() { if [[ -t 1 ]]; then printf '\e[?25h\e[?7h'; fi; }
trap _restore EXIT
trap 'exit 130' INT

# _list many|one "question" "label|description[|off]" ...: draws the list and
# reads keys until Enter. With many, an item ending in |off starts unticked.
# Fails when q cancels it.
_list() {
  local mode="$1" question="$2" item i n cur=0 key rest width=0 hint all mark tick cols room desc rest_
  shift 2
  local labels=() descs=() ticks=()
  for item in "$@"; do
    labels+=("${item%%|*}")
    rest_=${item#*|}; [[ "$item" == *"|"* ]] || rest_=""
    if [[ "$rest_" == *"|off" ]]; then descs+=("${rest_%|off}"); ticks+=(0); else descs+=("$rest_"); ticks+=(1); fi
    if (( ${#labels[-1]} > width )); then width=${#labels[-1]}; fi
  done
  n=${#labels[@]}
  if (( n == 0 )); then note "nothing to pick from"; return 1; fi
  hint="↑↓ move · enter pick · q cancel"
  [[ $mode == many ]] && hint="↑↓ move · space tick · a all · enter ok · q cancel"
  printf '  %s❔ %s%s   %s%s%s\n\n' "$BLUE" "$question" "$RESET" "$DIM" "$hint" "$RESET"
  # A line wider than the terminal would wrap and take two rows, and the
  # redraw, n rows up, would then start too low: cut each description to
  # fit, and turn off wrapping while the list is up.
  cols=$(tput cols 2>/dev/null || echo 80)
  room=$(( cols - width - 11 ))
  [[ -t 1 ]] && printf '\e[?25l\e[?7l'
  # --yes draws the list once, as it starts, and takes it: Enter.
  if (( YES )); then key=""; else key=x; fi
  local drawn=0
  while :; do
    # Off a terminal the list is drawn once, and the pick shown at the end:
    # a redraw moves the cursor up, which a log can't.
    if (( drawn )) && [[ ! -t 1 ]]; then :; else
    for ((i = 0; i < n; i++)); do
      desc=${descs[i]}
      # Cut by the columns it takes, not its characters: an emoji is two.
      if (( $(width_of "$desc") > room )); then
        while [[ -n "$desc" ]] && (( $(width_of "$desc") > room - 1 )); do desc=${desc%?}; done
        if (( room > 1 )); then desc="$desc…"; else desc=""; fi
      fi
      mark="  " tick=""
      if (( i == cur )); then mark="$BLUE❯$RESET "; fi
      if [[ $mode == many ]]; then
        if (( ticks[i] )); then tick="${GREEN}[x]${RESET} "; else tick="[ ] "; fi
      fi
      [[ -t 1 ]] && printf '\e[2K'
      printf '  %s%s%-*s  %s%s%s\n' "$mark" "$tick" "$width" "${labels[i]}" "$DIM" "$desc" "$RESET"
    done
    fi
    drawn=1
    if [[ -z "$key" ]]; then break; fi
    IFS= read -rsn1 key || key=""
    if [[ $key == $'\e' ]]; then
      IFS= read -rsn2 -t 0.05 rest || rest=""
      key+=$rest
    fi
    case "$key" in
      $'\e[A' | k) cur=$(((cur - 1 + n) % n)) ;;
      $'\e[B' | j) cur=$(((cur + 1) % n)) ;;
      ' ') if [[ $mode == many ]]; then ticks[cur]=$((1 - ticks[cur])); fi ;;
      a | A)
        if [[ $mode == many ]]; then
          all=1
          for ((i = 0; i < n; i++)); do (( ticks[i] )) || all=0; done
          for ((i = 0; i < n; i++)); do ticks[i]=$((1 - all)); done
        fi
        ;;
      q | Q)
        [[ -t 1 ]] && printf '\e[?25h\e[?7h'
        note "cancelled"
        return 1
        ;;
      '') break ;;
    esac
    if [[ -t 1 ]]; then printf '\e[%dA' "$n"; fi
  done
  if [[ -t 1 ]]; then printf '\e[?25h\e[?7h'
  elif (( ! YES )); then printf '  %s❯%s %s\n' "$BLUE" "$RESET" "${labels[cur]}"; fi
  # shellcheck disable=SC2034  # read by the script, below the marker
  PICKED=() LEFT_OUT=() PICKED_ONE="${labels[cur]}"
  for ((i = 0; i < n; i++)); do
    if (( ticks[i] )); then PICKED+=("${labels[i]}"); else LEFT_OUT+=("${labels[i]}"); fi
  done
  return 0
}

# choose_one "question" "label|description" ...: a radio list, the first item
# picked to start with. Sets PICKED_ONE.
choose_one() { _list one "$@"; }

# choose_many "question" "label|description[|off]" ...: a checkbox list,
# every item ticked to start with but those ending in |off. Sets PICKED and
# LEFT_OUT.
choose_many() { _list many "$@"; }

# picked LABEL: whether the last choose_many ticked LABEL.
picked() {
  local p
  for p in "${PICKED[@]}"; do [[ "$p" == "$1" ]] && return 0; done
  return 1
}
# ── end of questions ──────────────────────────────────────────────────────

# ── values ────────────────────────────────────────────────────────────────
WRITTEN_ENV=()    # keys write_env wrote this run
WRITTEN_SECRET=() # secrets set_secret set this run
SKIPPED=()        # what is left to do by hand: finish lists it

# write_env KEY VALUE: sets KEY='VALUE' in ENV_FILE, replacing any line of
# KEY, and sets $KEY. Creates ENV_FILE at mode 0600.
write_env() {
  local key="$1" value="$2" tmp sq="'\\''"
  [[ -e "$ENV_FILE" ]] || (umask 077 && : > "$ENV_FILE")
  tmp=$(mktemp)
  grep -vE "^${key}=" "$ENV_FILE" > "$tmp" || true
  printf "%s='%s'\n" "$key" "${value//\'/$sq}" >> "$tmp"
  cat "$tmp" > "$ENV_FILE"
  rm -f "$tmp"
  # 0600 also for a file that was there already, as copied from an example.
  if [[ -f "$ENV_FILE" ]]; then chmod 600 "$ENV_FILE"; fi
  printf -v "$key" '%s' "$value"
  WRITTEN_ENV+=("$key")
  done_ "wrote" "$key → $(tilde "$ENV_FILE")"
}

# set_secret NAME VALUE: a GitHub Actions secret, with gh. Left for later,
# and listed by finish, when gh is not ready.
set_secret() {
  local name="$1" value="$2"
  if command -v gh >/dev/null 2>&1 && gh auth status >/dev/null 2>&1; then
    if printf '%s' "$value" | gh secret set "$name" >/dev/null 2>&1; then
      WRITTEN_SECRET+=("$name")
      done_ "set" "GitHub secret $name"
      return
    fi
  fi
  SKIPPED+=("GitHub secret $name: gh secret set $name")
  warn "gh not ready: GitHub secret $name left for later"
}

# set_var NAME VALUE: a GitHub Actions variable, with gh.
set_var() {
  local name="$1" value="$2"
  if command -v gh >/dev/null 2>&1 && gh auth status >/dev/null 2>&1; then
    if gh variable set "$name" --body "$value" >/dev/null 2>&1; then
      done_ "set" "GitHub variable $name"
      return
    fi
  fi
  SKIPPED+=("GitHub variable $name: gh variable set $name")
  warn "gh not ready: GitHub variable $name left for later"
}

# open_url URL: opens it in the person's browser, WSL included.
open_url() {
  local url="$1"
  done_ "opening" "$url"
  # In the background: some openers wait for the browser to close.
  # explorer.exe exits 1 even when it opened the page.
  if   command -v wslview      >/dev/null 2>&1; then (wslview "$url" >/dev/null 2>&1 &)
  elif command -v explorer.exe >/dev/null 2>&1; then (explorer.exe "$url" >/dev/null 2>&1 &)
  elif command -v xdg-open     >/dev/null 2>&1; then (xdg-open "$url" >/dev/null 2>&1 &)
  elif command -v open         >/dev/null 2>&1; then (open "$url" >/dev/null 2>&1 &)
  else warn "no browser: open $url yourself"; fi
}

# ── flow ──────────────────────────────────────────────────────────────────

ARGS=()          # what parse_flags left: the script's own arguments
_STAGE_INDEX=0

# usage: the common flags, then the script's own USAGE.
usage() {
  printf 'Usage: %s [-y | --yes] [-h | --help]%s\n\n' "$SCRIPT" "${USAGE_ARGS:+ $USAGE_ARGS}"
  printf '  -y, --yes    Take every default without asking. Runs without a terminal.\n'
  printf '  -h, --help   Show this help.\n'
  [[ -n "$USAGE" ]] && printf '\n%s\n' "$USAGE"
  return 0
}

# own_flag FLAG: a script defines it to take a flag of its own; succeeds when
# it did. Unknown flags are an error.
own_flag() { return 1; }

# start "$@": reads the flags into YES and ARGS, then makes sure there is a
# terminal to ask on. Under `curl | bash` stdin is the script, so questions
# read /dev/tty; with --yes nothing is asked, so none is needed.
start() {
  while (( $# )); do
    case "$1" in
      -y | --yes) YES=1 ;;
      -h | --help) usage; exit 0 ;;
      --) shift; ARGS+=("$@"); break ;;
      -*) own_flag "$1" || { error "unknown flag $1"; usage >&2; exit 2; } ;;
      *) ARGS+=("$1") ;;
    esac
    shift
  done
  if [[ ! -t 0 ]] && (( ! YES )); then
    if { : < /dev/tty; } 2>/dev/null; then
      exec < /dev/tty
    else
      error "no terminal to ask on: run it with --yes"
      exit 1
    fi
  fi
}

# _clear: a fresh screen for each stage, so only it shows. Nothing in a log.
# With --yes nothing waits between screens, so none is cleared: what each
# stage printed, its warnings and errors, stays to read. Scrollback stays too.
_clear() {
  [[ -t 1 ]] && (( ! YES )) || return 0
  printf '\033[2J\033[H'
}

# pause "message": waits for Enter. --yes goes straight on.
pause() {
  if (( YES )); then return; fi
  printf '  %s%s%s ' "$DIM" "${1:-Press Enter to continue}" "$RESET"
  read -r _ || true
}

# emoji_of "Title": the stage's emoji, from STAGES.
emoji_of() {
  local s
  for s in "${STAGES[@]}"; do
    if [[ "${s#*|}" == "$1" ]]; then printf '%s' "${s%%|*}"; return; fi
  done
  printf '•'
}

# plan "line" ...: what a screen does, one short line each.
plan() {
  local line
  for line in "$@"; do step "$line"; done
  printf '\n'
}

# intro "line" ...: the opening screen. The box, 🧭 Contents with every
# stage of STAGES, then what the walkthrough does.
intro() {
  local i s
  _clear
  box "8bit industries" "$EMOJI  $NAME" "${#STAGES[@]} stages · one screen each" "Ctrl-C stops it; safe to run again"
  heading "🧭 Contents"
  printf '\n'
  for ((i = 0; i < ${#STAGES[@]}; i++)); do
    s=${STAGES[i]}
    printf '  %2d. %s %s\n' $((i + 1)) "${s%%|*}" "${s#*|}"
  done
  printf '\n'
  plan "$@"
  pause "Press Enter to start"
}

# stage "Title": a new screen. The box with the stage's number and title.
SECTION=""       # the stage now running: record files under it
stage() {
  _clear
  _STAGE_INDEX=$((_STAGE_INDEX + 1))
  SECTION="$1"
  box "8bit industries" "$EMOJI  $NAME · stage $_STAGE_INDEX/${#STAGES[@]}" "$(emoji_of "$1") $1"
  printf '\n'
}

# done_stage: the end of a screen; waits for Enter.
done_stage() {
  printf '\n'
  pause "Press Enter for the next stage"
}

# ── what went where: the closing summary ─────────────────────────────────
SUMMARY_SECTIONS=() # the stages that recorded something, in order
SUMMARY_ITEMS=()    # "stage<TAB>what<TAB>where"

# record WHAT WHERE: one line of 📋 Summary, under the current stage.
record() {
  local s key known=0
  key="$(emoji_of "$SECTION") $SECTION"
  for s in "${SUMMARY_SECTIONS[@]}"; do
    if [[ "$s" == "$key" ]]; then known=1; break; fi
  done
  (( known )) || SUMMARY_SECTIONS+=("$key")
  SUMMARY_ITEMS+=("$key"$'\t'"$1"$'\t'"${2/#$HOME/\~}")
}

# summary: what each stage recorded, grouped per stage in the order they ran.
summary() {
  local sec item s what where width
  for sec in "${SUMMARY_SECTIONS[@]}"; do
    width=0
    for item in "${SUMMARY_ITEMS[@]}"; do
      IFS=$'\t' read -r s what where <<<"$item"
      if [[ "$s" == "$sec" && ${#what} -gt $width ]]; then width=${#what}; fi
    done
    tool_start "$sec"
    for item in "${SUMMARY_ITEMS[@]}"; do
      IFS=$'\t' read -r s what where <<<"$item"
      [[ "$s" == "$sec" ]] || continue
      printf '  %-*s  %s→%s %s\n' "$width" "$what" "$DIM" "$RESET" "$where"
    done
    tool_end
  done
}

# finish "next step" ...: the closing screen. The result box, 📋 Summary,
# what is left to do by hand, then what to do next.
finish() {
  local result="✔ done · ${#STAGES[@]} stages" s
  _clear
  if (( ${#SKIPPED[@]} )); then result="$result · ${#SKIPPED[@]} left to do"; fi
  box "8bit industries" "$EMOJI  $NAME" "$result"
  heading "📋 Summary"
  summary
  if (( ${#SKIPPED[@]} )); then
    printf '\n'; warn "Left to do:"
    for s in "${SKIPPED[@]}"; do note "  - $s"; done
  fi
  if (( $# )); then
    heading "➡️  Next"
    printf '\n'
    plan "$@"
  fi
  printf '  %s%s✔ Done%s\n\n' "$BOLD" "$GREEN" "$RESET"
}

# ──────────────────────────────────────────────────────────────────────────
# STEPS: the script's own part, below. Set NAME, EMOJI, STAGES and USAGE,
# then run it from one function, called on the last line: bash then reads
# the whole file before the first question, so an edit mid-run can't break it.
# ──────────────────────────────────────────────────────────────────────────

# The release signing key of one Android repository: creates a keystore,
# has you back it up, and stores it as the four repository secrets
# pipeline.keyboard.yaml signs with:
#
#   ANDROID_KEYSTORE_BASE64    the keystore file, base64-encoded
#   ANDROID_KEYSTORE_PASSWORD  its password
#   ANDROID_KEY_ALIAS          the key inside it
#   ANDROID_KEY_PASSWORD       the key's password (the same: PKCS12 has one)
#
# Nothing goes to a .env: the password stays in memory for one run, and the
# keystore file is what a re-run resumes from. It lives outside every
# repository, in KEYSTORE_FILE.
#
# THE KEY IS THE APPLICATION'S IDENTITY. Android only installs an update
# signed with the key of the build it replaces. Lose the key or its password
# and every device has to uninstall the application, and lose its data, to
# take a build signed with a new one. The backup stage is there for that.

NAME="ANDROID SIGNING KEY"
EMOJI="🔏"
SCRIPT="signing.sh"
USAGE_ARGS="[--keystore=FILE] [--alias=NAME] [OWNER/REPOSITORY]"
STAGES=(
  "🧰|Preflight"
  "🔐|Keystore password"
  "🔑|Keystore"
  "💾|Backup"
  "🐙|Repository secrets"
)
USAGE="  --keystore=FILE   The keystore to create or reuse
                    (default: ~/.local/share/android-signing/OWNER/REPOSITORY.p12).
                    KEYSTORE_FILE in the environment is no longer read.
  --alias=NAME      The key inside it (default: release).
  OWNER/REPOSITORY  The repository to sign for (default: 8bit-industries/keyboard).

  It asks for the keystore password, so --yes stops at that stage."

KEYSTORE_FILE="" # --keystore=FILE; else the default above
KEY_ALIAS=""     # --alias=NAME; else release

# own_flag FLAG: --keystore=FILE and --alias=NAME.
own_flag() {
  case "$1" in
    # The shell expands no ~ after "=", so it is done here.
    --keystore=?*) KEYSTORE_FILE="${1#--keystore=}"; KEYSTORE_FILE="${KEYSTORE_FILE/#\~/$HOME}" ;;
    --alias=?*) KEY_ALIAS="${1#--alias=}" ;;
    *) return 1 ;;
  esac
}

# die "message": stops the run. A half-configured signing key is worse than
# a walkthrough that refuses to go on.
die() { error "$1"; printf '\n' >&2; exit 1; }

# in_foreground: whether this process may read the terminal. One started
# with & reads it only to be stopped (SIGTTIN), so it would hang unseen.
# Read from ps, never from /dev/tty.
in_foreground() {
  local pgid tpgid
  [[ -t 0 ]] || return 0
  pgid=$(ps -o pgid= -p $$ 2>/dev/null | tr -d ' ') || return 0
  tpgid=$(ps -o tpgid= -p $$ 2>/dev/null | tr -d ' ') || return 0
  [[ -z "$pgid" || -z "$tpgid" || "$pgid" == "$tpgid" ]]
}

# keystore_opens: the password in KEYSTORE_PASSWORD opens KEYSTORE_FILE and
# the key is in it. The password goes in the environment, never in argv.
keystore_opens() {
  KEYSTORE_PASSWORD="$KEYSTORE_PASSWORD" "$KEYTOOL" -list \
    -keystore "$KEYSTORE_FILE" -storepass:env KEYSTORE_PASSWORD \
    -alias "$KEY_ALIAS" >/dev/null 2>&1
}

# key_opens: the password in KEY_PASSWORD opens the key. A certificate
# request to /dev/null needs the private key, and changes nothing. PKCS12
# has one password, so there it is the keystore's.
key_opens() {
  KEYSTORE_PASSWORD="$KEYSTORE_PASSWORD" KEY_PASSWORD="$KEY_PASSWORD" "$KEYTOOL" -certreq \
    -keystore "$KEYSTORE_FILE" -storepass:env KEYSTORE_PASSWORD \
    -alias "$KEY_ALIAS" -keypass:env KEY_PASSWORD -file /dev/null >/dev/null 2>&1
}

# key_aliases: the keys in KEYSTORE_FILE, comma-separated; fails when the
# password doesn't open it.
key_aliases() {
  KEYSTORE_PASSWORD="$KEYSTORE_PASSWORD" "$KEYTOOL" -list \
    -keystore "$KEYSTORE_FILE" -storepass:env KEYSTORE_PASSWORD 2>/dev/null \
    | awk -F', ' '/PrivateKeyEntry/ { printf "%s%s", sep, $1; sep = ", " }'
}

# fingerprint: SHA-256 of the signing certificate. Identity, not a secret.
fingerprint() {
  KEYSTORE_PASSWORD="$KEYSTORE_PASSWORD" "$KEYTOOL" -list -v \
    -keystore "$KEYSTORE_FILE" -storepass:env KEYSTORE_PASSWORD \
    -alias "$KEY_ALIAS" 2>/dev/null \
    | awk '/^[[:space:]]*SHA256: / && !seen { sub(/^[[:space:]]*SHA256: /, ""); print; seen = 1 }'
}

# repo_secret NAME VALUE: a secret on GH_REPOSITORY. Stops on failure: the
# pipeline can't sign without all four, so a skip would only move the
# failure to the first release.
repo_secret() {
  local name="$1" value="$2"
  printf '%s' "$value" | gh secret set "$name" --repo "$GH_REPOSITORY" >/dev/null \
    || die "could not set secret $name: check gh auth status, then run it again"
  WRITTEN_SECRET+=("$name")
  done_ "set" "$name"
  record "$name" "$GH_REPOSITORY"
}

run() {

start "$@"

GH_REPOSITORY="${ARGS[0]:-8bit-industries/keyboard}"
[[ "$GH_REPOSITORY" =~ ^[^/]+/[^/]+$ ]] || die "$GH_REPOSITORY is no OWNER/REPOSITORY: run $SCRIPT --help"
GH_OWNER="${GH_REPOSITORY%%/*}"
GH_NAME="${GH_REPOSITORY##*/}"
KEY_ALIAS="${KEY_ALIAS:-release}"
KEYSTORE_FILE="${KEYSTORE_FILE:-$HOME/.local/share/android-signing/$GH_OWNER/$GH_NAME.p12}"
SECRETS_URL="https://github.com/$GH_REPOSITORY/settings/secrets/actions"

(( YES )) || in_foreground || die "it asks questions: run it in the foreground, without &"

intro "Creates the release signing key of $GH_REPOSITORY, or reuses yours." \
  "Has you back it up in your password manager." \
  "Stores it as the four signing secrets of the repository."

stage "Preflight"
plan "Checks gh, keytool and your rights on $GH_REPOSITORY." \
  "Stops rather than warns: a key on the wrong repository signs nothing."
command -v gh >/dev/null 2>&1 || die "gh not found: install it from https://cli.github.com"
command -v base64 >/dev/null 2>&1 || die "base64 not found: install coreutils"
gh auth status >/dev/null 2>&1 || die "gh not signed in: run gh auth login"

GH_LOGIN="$(gh api /user --jq .login 2>/dev/null)" || die "could not read your GitHub login: check gh auth status"
done_ "signed in" "as $GH_LOGIN"

GH_REPO_ADMIN="$(gh api "/repos/$GH_REPOSITORY" --jq .permissions.admin 2>/dev/null || true)"
[[ "$GH_REPO_ADMIN" == "true" ]] || die "no admin rights on $GH_REPOSITORY: secrets need them"
done_ "admin" "on $GH_REPOSITORY"

# keytool comes with every JDK but is often not on PATH.
if command -v keytool >/dev/null 2>&1; then KEYTOOL="$(command -v keytool)"
elif [[ -n "${JAVA_HOME:-}" && -x "$JAVA_HOME/bin/keytool" ]]; then KEYTOOL="$JAVA_HOME/bin/keytool"
else die "keytool not found: install a JDK, or set JAVA_HOME to one"; fi
done_ "keytool" "$KEYTOOL"
record "keytool" "$KEYTOOL"

EXISTING_SECRETS="$(gh secret list --repo "$GH_REPOSITORY" --json name --jq '.[].name' 2>/dev/null)" \
  || die "could not list the secrets of $GH_REPOSITORY: check your rights on it"
if grep -qx ANDROID_KEYSTORE_BASE64 <<< "$EXISTING_SECRETS"; then
  warn "$GH_REPOSITORY has a signing key already."
  if [[ -f "$KEYSTORE_FILE" ]]; then
    note "This run reuses the keystore in $(tilde "$KEYSTORE_FILE"): the same key again."
  else
    warn "No keystore in $(tilde "$KEYSTORE_FILE"): this run makes a NEW key."
    warn "Builds signed with it can't update an install of an earlier build."
    # A keystore under another name, such as the repository's name before a
    # rename, is most likely the key in the secrets.
    for other in "$(dirname "$KEYSTORE_FILE")"/*.p12; do
      [[ -f "$other" ]] && note "Found $(tilde "$other"): reuse it with --keystore=$(printf '%q' "$other")"
    done
    note "To keep the old key, stop, restore its keystore, then run it again."
    confirm "Replace the signing key of $GH_REPOSITORY?" || die "stopped: nothing changed"
  fi
fi
done_stage

stage "Keystore password"
plan "One password protects the keystore." \
  "It comes from your password manager, so it is saved before it is used."
step "Create an entry named '$GH_REPOSITORY Android signing key'."
step "Generate a password of 20 or more letters and digits in it."
step "Save the entry, then copy the password."
printf '\n'
while true; do
  # Under --yes, ask_secret has said why already.
  if ! ask_secret KEYSTORE_PASSWORD "Keystore password:"; then
    (( YES )) || error "no password: run it again"
    exit 1
  fi
  if (( ${#KEYSTORE_PASSWORD} < 6 )); then
    warn "Too short: keytool needs 6 characters or more."; continue
  fi
  if [[ -f "$KEYSTORE_FILE" ]]; then
    keystore_opens && break
    # The password opens the keystore, but the key isn't in it.
    if aliases=$(key_aliases); then
      [[ -n "$aliases" ]] || die "no private key in $(tilde "$KEYSTORE_FILE"): pick a keystore with one"
      die "no key '$KEY_ALIAS' in $(tilde "$KEYSTORE_FILE"), only: $aliases. Pick one with --alias=NAME"
    fi
    warn "It doesn't open $(tilde "$KEYSTORE_FILE")."
    continue
  fi
  ask_secret KEYSTORE_PASSWORD_AGAIN "Once more:" || die "no password: run it again"
  [[ "$KEYSTORE_PASSWORD" == "$KEYSTORE_PASSWORD_AGAIN" ]] && break
  warn "The two don't match."
done
done_ "password" "accepted"
# A keystore from elsewhere, such as a JKS, may give its key a password of
# its own: ANDROID_KEY_PASSWORD has to be that one.
KEY_PASSWORD="$KEYSTORE_PASSWORD"
if [[ -f "$KEYSTORE_FILE" ]] && ! key_opens; then
  warn "The key '$KEY_ALIAS' has a password of its own."
  while true; do
    if ! ask_secret KEY_PASSWORD "Key password:"; then
      (( YES )) || error "no key password: run it again"
      exit 1
    fi
    key_opens && break
    warn "It doesn't open the key '$KEY_ALIAS'."
  done
  done_ "key password" "accepted"
fi
done_stage

stage "Keystore"
if [[ -f "$KEYSTORE_FILE" ]]; then
  plan "Reuses the keystore from an earlier run: your password opens it." \
    "Another one would be a different key."
  record "keystore" "$KEYSTORE_FILE (reused)"
else
  plan "Creates $(tilde "$KEYSTORE_FILE") with keytool." \
    "A PKCS12 file with a 4096-bit RSA key '$KEY_ALIAS', for 10000 days, issued to $GH_OWNER."
  confirm "Create the signing key of $GH_REPOSITORY?" || die "stopped: nothing created"
  (umask 077 && mkdir -p "$(dirname "$KEYSTORE_FILE")")
  (umask 077 && KEYSTORE_PASSWORD="$KEYSTORE_PASSWORD" "$KEYTOOL" -genkeypair \
    -keystore "$KEYSTORE_FILE" -storetype PKCS12 -storepass:env KEYSTORE_PASSWORD \
    -alias "$KEY_ALIAS" -keyalg RSA -keysize 4096 -validity 10000 \
    -dname "CN=$GH_OWNER" >/dev/null 2>&1) || die "keytool could not create the keystore: check the JDK"
  keystore_opens || die "the new keystore doesn't open with the password: delete $(tilde "$KEYSTORE_FILE") and run it again"
  done_ "created" "$(tilde "$KEYSTORE_FILE")"
  record "keystore" "$KEYSTORE_FILE (created)"
fi
FINGERPRINT="$(fingerprint)"
[[ -n "$FINGERPRINT" ]] || die "could not read the certificate's fingerprint: check the keystore"
note "Certificate SHA-256, as the pipeline prints it when it signs:"
note "  $FINGERPRINT"
record "fingerprint" "$FINGERPRINT"
done_stage

stage "Backup"
plan "GitHub secrets can't be read back once set." \
  "The file and its password are the only copy."
warn "Lose them and no build can update an installed one again."
step "Open the entry '$GH_REPOSITORY Android signing key'."
step "Attach this file:  $KEYSTORE_FILE"
step "Add the fingerprint as a note:  $FINGERPRINT"
step "Save the entry."
printf '\n'
[[ "$KEY_PASSWORD" == "$KEYSTORE_PASSWORD" ]] || step "Save the key password in it too."
confirm "Are the keystore file and its passwords in your password manager?" \
  || die "stopped before the secrets: back the keystore up, then run it again"
record "backup" "your password manager"
done_stage

stage "Repository secrets"
plan "Four secrets, read by every build but a pull request's." \
  "Pull requests build unsigned and never see them."
repo_secret ANDROID_KEYSTORE_BASE64 "$(base64 < "$KEYSTORE_FILE" | tr -d '\n')"
repo_secret ANDROID_KEYSTORE_PASSWORD "$KEYSTORE_PASSWORD"
repo_secret ANDROID_KEY_ALIAS "$KEY_ALIAS"
repo_secret ANDROID_KEY_PASSWORD "$KEY_PASSWORD"
note "Listed, without their values, at $SECRETS_URL"
done_stage

finish "Delete $(tilde "$KEYSTORE_FILE") once you trust the copy in your password manager." \
  "The next merge to the default branch builds a signed release."
}

run "$@"; exit
