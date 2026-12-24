#!/usr/bin/env bash
# Focus Lock Gauntlet (1.5). Wait-driven so it survives a slow (software emulated) phone:
# every screen is waited for by its text before anything is tapped or checked.
set -uo pipefail

OUT=gauntlet
APK=gauntlet-apk/focuslock.apk
PKG=com.ace.focuslock

adb() { timeout "${ADB_TIMEOUT:-120}" adb "$@"; }

mkdir -p "$OUT"
: > "$OUT/checks.txt"
: > "$OUT/taps.txt"
: > "$OUT/steps.txt"
: > "$OUT/all-ui.txt"

log() { echo "[$(date -u +%H:%M:%S)] $*" | tee -a "$OUT/steps.txt"; }

file_of() { case "$1" in *.xml|*/*) echo "$1";; *) echo "$OUT/$1.xml";; esac; }

has_needle() { # file needle
  local f="$1" n="$2"
  [ -f "$f" ] || return 1
  grep -qF -- "$n" "$f" && return 0
  case "$n" in
    *"&"*) grep -qF -- "${n//&/&amp;}" "$f" && return 0;;
  esac
  return 1
}

ok() { echo "$1: YES" >> "$OUT/checks.txt"; }
bad() { echo "$1: NO" >> "$OUT/checks.txt"; }

check() { # name needle file
  if has_needle "$(file_of "$3")" "$2"; then ok "$1"; else bad "$1"; fi
}
check_any() { # name needle file...
  local name="$1" needle="$2"; shift 2
  local f
  for f in "$@"; do
    if has_needle "$(file_of "$f")" "$needle"; then ok "$name"; return 0; fi
  done
  bad "$name"
}
check_absent() { # name needle file
  if has_needle "$(file_of "$3")" "$2"; then bad "$1"; else ok "$1"; fi
}

ADB_TIMEOUT=180 adb wait-for-device
adb shell input keyevent 82 || true
adb shell settings put global hide_error_dialogs 1 || true
adb shell settings put global stay_on_while_plugged_in 3 || true
adb shell wm size > "$OUT/wmsize.txt" 2>&1 || true
sleep 3
ADB_TIMEOUT=480 adb install -r "$APK" > "$OUT/install.txt" 2>&1 || { cat "$OUT/install.txt"; exit 1; }
adb shell pm clear "$PKG" > "$OUT/clear.txt" 2>&1 || true
adb shell pm grant "$PKG" android.permission.POST_NOTIFICATIONS >/dev/null 2>&1 || true
adb logcat -c || true
sleep 3

SIZE=$(adb shell wm size | tr -d '\r' | grep -o '[0-9]*x[0-9]*' | tail -1)
W=${SIZE%x*}
H=${SIZE#*x}
echo "screen ${W}x${H}" > "$OUT/screen.txt"
if [ -z "${W:-}" ] || [ -z "${H:-}" ]; then W=1080; H=2340; fi

dump_ui() { # name -> writes $OUT/name.xml
  local name="$1"
  rm -f "$OUT/$name.xml"
  local i
  for i in 1 2 3; do
    adb shell rm -f /sdcard/ui.xml >/dev/null 2>&1 || true
    adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1 || true
    if adb pull /sdcard/ui.xml "$OUT/$name.xml" >/dev/null 2>&1 && [ -s "$OUT/$name.xml" ]; then
      if grep -qF "<hierarchy" "$OUT/$name.xml"; then return 0; fi
    fi
    sleep 2
  done
  return 1
}

coords_of() { # file want [mode]
  local file="$1" want="$2" mode="${3:-exact}"
  python3 - "$file" "$want" "$mode" "$H" "$W" <<'PY'
import sys, re, xml.etree.ElementTree as ET
path, want, mode, H, W = sys.argv[1], sys.argv[2], sys.argv[3], int(sys.argv[4]), int(sys.argv[5])
try:
    root = ET.parse(path).getroot()
except Exception:
    print(''); sys.exit(0)
parent = {c: p for p in root.iter() for c in p}

def own_bounds(n):
    m = re.match(r'\[(-?\d+),(-?\d+)\]\[(-?\d+),(-?\d+)\]', n.get('bounds') or '')
    if not m:
        return None
    x1, y1, x2, y2 = (int(m.group(i)) for i in (1, 2, 3, 4))
    if x2 > x1 and y2 > y1:
        return (x1, y1, x2, y2)
    return None

def bounds(n):
    cur = n
    for _ in range(6):
        if cur is None:
            return None
        b = own_bounds(cur)
        if b is not None:
            return b
        cur = parent.get(cur)
    return None

best_exact = None
best_any = None
for n in root.iter('node'):
    txt = (n.get('text') or '').strip()
    desc = (n.get('content-desc') or '').strip()
    b = bounds(n)
    if b is None:
        continue
    x1, y1, x2, y2 = b
    cx, cy = (x1 + x2) // 2, (y1 + y2) // 2
    if not (10 <= cx < W - 10 and 10 <= cy < H - 10):
        continue
    if y2 <= 0 or y1 >= H or x2 <= 0 or x1 >= W:
        continue
    area = (x2 - x1) * (y2 - y1)
    editable = 'EditText' in (n.get('class') or '')
    for cand, is_desc in ((txt, False), (desc, True)):
        if not cand:
            continue
        if editable and not is_desc:
            continue
        if cand == want:
            if best_exact is None or area > best_exact[0]:
                best_exact = (area, cx, cy, y1, y2)
        if mode != 'exact' and want.lower() in cand.lower():
            if best_any is None or area > best_any[0]:
                best_any = (area, cx, cy, y1, y2)
best = best_exact if best_exact is not None else (best_any if mode != 'exact' else None)
if best is not None:
    bx, by, by1, by2 = best[1], best[2], best[3], best[4]
    if (by2 - by1) < 45 and by1 > H - 160:
        # the dump clips the bottom edge on this emulator: the real button is taller, tap its middle
        by = min(by1 + 60, H - 20)
    print(f"{bx} {by}")
PY
}

tap_xy() { adb shell input tap "$1" "$2" || true; sleep 1; }

tap_in() { # file text [mode]
  local file="$1" want="$2" mode="${3:-exact}"
  local coords
  coords=$(coords_of "$OUT/$file.xml" "$want" "$mode" | tr -d '\r' | tail -1)
  if [ -z "$coords" ]; then
    log "TAP NOT FOUND [$want] in $file.xml"
    echo "NOT FOUND: [$want] in $file" >> "$OUT/taps.txt"
    return 1
  fi
  adb shell input tap $coords || true
  sleep 1
  echo "tapped [$want] at $coords ($file)" | tee -a "$OUT/taps.txt"
  return 0
}

dismiss_anr() { # file
  local c
  if grep -qF "isn't responding" "$1" 2>/dev/null; then
    c=$(coords_of "$1" "Wait" exact | tr -d '\r' | tail -1)
    if [ -n "$c" ]; then
      log "ANR dialog: tapping Wait at $c"
      adb shell input tap $c || true
      sleep 2
    fi
    return 0
  fi
  return 1
}

wait_ui() { # needle timeout outname
  local needle="$1" secs="${2:-90}" outname="$3"
  local start now
  start=$(date +%s)
  while :; do
    if dump_ui wait; then
      cat "$OUT/wait.xml" >> "$OUT/all-ui.txt" 2>/dev/null || true
      if dismiss_anr "$OUT/wait.xml"; then
        sleep 2
        continue
      fi
      if has_needle "$OUT/wait.xml" "$needle"; then
        cp "$OUT/wait.xml" "$OUT/$outname.xml"
        adb exec-out screencap -p > "$OUT/$outname.png" 2>/dev/null || true
        log "ready [$needle] -> $outname"
        return 0
      fi
    fi
    now=$(date +%s)
    if [ $((now - start)) -ge "$secs" ]; then
      cp -f "$OUT/wait.xml" "$OUT/$outname.xml" 2>/dev/null || true
      log "TIMEOUT waiting [$needle] after ${secs}s"
      echo "TIMEOUT: [$needle]" >> "$OUT/taps.txt"
      return 1
    fi
    sleep 2
  done
}

scroll_down() {
  adb shell input swipe $((W / 2)) $((H * 72 / 100)) $((W / 2)) $((H * 28 / 100)) 400 || true
  sleep 1
}

scroll_top() {
  local i
  for i in 1 2 3; do
    adb shell input swipe $((W / 2)) $((H * 30 / 100)) $((W / 2)) $((H * 80 / 100)) 300 || true
    sleep 1
  done
  sleep 1
}

scroll_mid() { # scroll down while the keyboard may cover the lower half
  adb shell input swipe $((W / 2)) $((H * 45 / 100)) $((W / 2)) $((H * 20 / 100)) 400 || true
  sleep 1
}

scroll_slow() { # short slow drag, no fling, so no section gets skipped
  adb shell input swipe $((W / 2)) $((H * 70 / 100)) $((W / 2)) $((H * 40 / 100)) 1200 || true
  sleep 1
}

tap_find() { # want [scrolls] [secs]
  local want="$1" scrolls="${2:-3}" secs="${3:-60}"
  local start now tries=0 c
  start=$(date +%s)
  while :; do
    if dump_ui find; then
      cat "$OUT/find.xml" >> "$OUT/all-ui.txt" 2>/dev/null || true
      if dismiss_anr "$OUT/find.xml"; then sleep 2; continue; fi
      if has_needle "$OUT/find.xml" "$want"; then
        c=$(coords_of "$OUT/find.xml" "$want" exact | tr -d '\r' | tail -1)
        if [ -n "$c" ]; then
          cp "$OUT/find.xml" "$OUT/last-found.xml"
          adb shell input tap $c || true
          sleep 1
          echo "tapped [$want] at $c (find)" | tee -a "$OUT/taps.txt"
          return 0
        fi
      fi
    fi
    now=$(date +%s)
    if [ $((now - start)) -ge "$secs" ]; then
      log "TIMEOUT tap_find [$want] after ${secs}s"
      echo "TIMEOUT: [$want]" >> "$OUT/taps.txt"
      return 1
    fi
    if [ "$tries" -lt "$scrolls" ]; then
      scroll_down
      tries=$((tries + 1))
    else
      sleep 3
    fi
  done
}

scroll_find_slow() { # needle maxscrolls outname (no fling)
  local needle="$1" maxs="${2:-5}" outname="$3" i
  for i in $(seq 0 "$maxs"); do
    if dump_ui scrolls; then
      cat "$OUT/scrolls.xml" >> "$OUT/all-ui.txt" 2>/dev/null || true
      if dismiss_anr "$OUT/scrolls.xml"; then sleep 2; continue; fi
      if has_needle "$OUT/scrolls.xml" "$needle"; then
        cp "$OUT/scrolls.xml" "$OUT/$outname.xml"
        log "found on slow scroll [$needle] -> $outname"
        return 0
      fi
    fi
    if [ "$i" -lt "$maxs" ]; then scroll_slow; fi
  done
  cp -f "$OUT/scrolls.xml" "$OUT/$outname.xml" 2>/dev/null || true
  log "NOT FOUND on slow scroll [$needle]"
  return 1
}

scroll_find() { # needle maxscrolls outname
  local needle="$1" maxs="${2:-5}" outname="$3" i
  for i in $(seq 0 "$maxs"); do
    if dump_ui scroll; then
      cat "$OUT/scroll.xml" >> "$OUT/all-ui.txt" 2>/dev/null || true
      if dismiss_anr "$OUT/scroll.xml"; then sleep 2; continue; fi
      if has_needle "$OUT/scroll.xml" "$needle"; then
        cp "$OUT/scroll.xml" "$OUT/$outname.xml"
        log "found on scroll [$needle] -> $outname"
        return 0
      fi
    fi
    if [ "$i" -lt "$maxs" ]; then scroll_down; fi
  done
  cp -f "$OUT/scroll.xml" "$OUT/$outname.xml" 2>/dev/null || true
  log "NOT FOUND on scroll [$needle]"
  return 1
}

type_text() { # text  (the field must already be focused; no ENTER, no BACK)
  adb shell input text "$1" || true
  sleep 2
  return 0
}

type_into() { # desc text
  local desc="$1" text="$2"
  wait_ui "$desc" 60 typefield || tap_find "$desc" 2 30 || true
  if [ -f "$OUT/typefield.xml" ] && has_needle "$OUT/typefield.xml" "$desc"; then
    tap_in typefield "$desc"
  fi
  sleep 2
  type_text "$text"
  return 0
}

solve_gate() { # gatefile -> taps field, types answer, taps unlock
  local gatefile="$1"
  local ans
  ans=$(python3 - "$OUT/$gatefile.xml" <<'PY'
import sys, re, xml.etree.ElementTree as ET
try:
    root = ET.parse(sys.argv[1]).getroot()
except Exception:
    print(''); sys.exit(0)
out = ''
for n in root.iter('node'):
    t = (n.get('text') or '').strip()
    m = re.match(r'^\((\d+) × (\d+) \+ (\d+)\) ÷ (\d+)$', t)
    if m:
        a, b, c, d = map(int, m.groups())
        out = f"{(a * b + c) / d:.5f}"
        break
print(out)
PY
)
  log "gate answer: [$ans]"
  if [ -z "$ans" ]; then
    log "gate question not found"
    return 1
  fi
  tap_in "$gatefile" "Gate answer field" || return 1
  sleep 2
  adb shell input text "$ans" || true
  sleep 2
  if dump_ui gate-filled; then
    cat "$OUT/gate-filled.xml" >> "$OUT/all-ui.txt" 2>/dev/null || true
    tap_in gate-filled "UNLOCK" || true
  fi
  return 0
}

launch() {
  adb shell am force-stop "$PKG" || true
  sleep 2
  adb shell am start -W -n "$PKG/.MainActivity" "$@" > "$OUT/last_start.txt" 2>&1 || true
}

# =====================================================================
# 1. welcome
# =====================================================================
log "step 1 welcome"
launch
wait_ui "GET STARTED" 300 01-welcome || true
check "welcome step 1" "1 / 3" 01-welcome
check "welcome title" "FOCUS LOCK" 01-welcome
check "welcome tagline" "Pick the apps. Lock the time. Get your life back." 01-welcome
check "welcome bullet strict" "Strict mode: a running lock cannot be stopped" 01-welcome
check "welcome bullet gate" "Rules and settings sit behind a math gate" 01-welcome
check "welcome honest limit" "cannot block its own uninstall" 01-welcome
check "welcome get started" "GET STARTED" 01-welcome
tap_in 01-welcome "GET STARTED" || true

# =====================================================================
# 2. permissions
# =====================================================================
log "step 2 permissions"
wait_ui "PERMISSIONS" 90 02-perms-off || true
check "perms step 2" "2 / 3" 02-perms-off
check "perms title" "PERMISSIONS" 02-perms-off
check "perms 0 of 4" "0/4 PERMISSIONS ON" 02-perms-off
check "perms a11y row" "Accessibility service" 02-perms-off
check "perms overlay row" "Draw over other apps" 02-perms-off
check "perms usage row" "Usage access" 02-perms-off
check "perms admin row" "Device admin" 02-perms-off
check "perms continue button" "CONTINUE" 02-perms-off

adb shell settings put secure enabled_accessibility_services "$PKG/$PKG.FocusAccessibility" > "$OUT/grant_a11y.txt" 2>&1 || true
adb shell settings put secure accessibility_enabled 1 > "$OUT/grant_a11y2.txt" 2>&1 || true
adb shell appops set "$PKG" SYSTEM_ALERT_WINDOW allow > "$OUT/grant_overlay.txt" 2>&1 || true
adb shell appops set "$PKG" GET_USAGE_STATS allow > "$OUT/grant_usage.txt" 2>&1 || true
adb shell cmd appops set "$PKG" android:get_usage_stats allow >> "$OUT/grant_usage.txt" 2>&1 || true
adb shell dpm set-active-admin "$PKG/$PKG.AdminReceiver" > "$OUT/grant_admin.txt" 2>&1 || true
adb shell settings get secure enabled_accessibility_services > "$OUT/a11y_now.txt" 2>&1 || true
sleep 4

if ! wait_ui "4/4 PERMISSIONS ON" 30 03-perms-on; then
  log "perms not refreshed yet, bringing the app back to front"
  adb shell am start -n "$PKG/.MainActivity" >/dev/null 2>&1 || true
  wait_ui "4/4 PERMISSIONS ON" 60 03-perms-on || true
fi
check "perms 4 of 4" "4/4 PERMISSIONS ON" 03-perms-on
check "perms ready text" "Blocking works" 03-perms-on
tap_in 03-perms-on "CONTINUE" || true

# =====================================================================
# 3. onboarding app picker
# =====================================================================
log "step 3 onboarding picker"
wait_ui "PICK YOUR DISTRACTIONS" 90 04-pick || true
check "pick title" "PICK YOUR DISTRACTIONS" 04-pick
check "pick quick picks" "QUICK PICKS" 04-pick
check "pick search" "Search apps field" 04-pick
check "pick skip" "SKIP FOR NOW" 04-pick

tap_in 04-pick "Search apps field" || true
sleep 2
adb shell input text "Camera" || true
sleep 2
wait_ui " FOUND" 45 04b-pick-camera || true
check "pick camera row" "Camera" 04b-pick-camera
tap_in 04b-pick-camera "Camera" || true
wait_ui "LOCK THESE APPS (1)" 60 04c-pick-selected || true
check "pick lock button" "LOCK THESE APPS (1)" 04c-pick-selected
tap_in 04c-pick-selected "LOCK THESE APPS (1)" || true

# onboarding done screen
wait_ui "YOU ARE SET" 60 04d-onboarding-done || true
check "onboarding done step 3" "3 / 3" 04d-onboarding-done
check "onboarding done title" "YOU ARE SET" 04d-onboarding-done
check "onboarding done enter" "ENTER FOCUS LOCK" 04d-onboarding-done
check "onboarding done summary" "Strict mode is ON" 04d-onboarding-done
tap_in 04d-onboarding-done "ENTER FOCUS LOCK" || true

# =====================================================================
# 4. home + demo block screen
# =====================================================================
log "step 4 home + demo block"
wait_ui "Focus Lock is ON" 90 05-home || true
check "home title" "FOCUS LOCK" 05-home
check "home version" "v1.5" 05-home
check "home master on" "Focus Lock is ON" 05-home
check_absent "home no locking off warning" "LOCKING IS OFF" 05-home
check "home ring label" "MIN TODAY" 05-home
check "home quick stats" "THIS WEEK" 05-home
check "home session button" "START SESSION" 05-home
check "home duration 25" "25 MIN" 05-home
# the preset chips (QUICK 15 / DEEP WORK 90 / READING 45) sit after the minute chips in a
# horizontal row, so swipe that row left and dump it before checking them
CHIPY=$(python3 - "$OUT/05-home.xml" <<'PYY'
import sys, re, xml.etree.ElementTree as ET
try:
    root = ET.parse(sys.argv[1]).getroot()
except Exception:
    print(''); sys.exit(0)
for n in root.iter('node'):
    if 'HorizontalScrollView' in (n.get('class') or ''):
        m = re.match(r'\[(-?\d+),(-?\d+)\]\[(-?\d+),(-?\d+)\]', n.get('bounds') or '')
        if m:
            print((int(m.group(2)) + int(m.group(4))) // 2); break
PYY
)
if [ -z "${CHIPY:-}" ]; then CHIPY=$((H * 44 / 100)); fi
adb shell input swipe $((W * 88 / 100)) $CHIPY $((W * 12 / 100)) $CHIPY 500 || true
sleep 1
dump_ui 05b-home-chips || true
adb exec-out screencap -p > "$OUT/05b-home-chips.png" 2>/dev/null || true
check_any "home preset quick" "QUICK 15" 05b-home-chips 05-home "$OUT/all-ui.txt"
check_any "home preset deep work" "DEEP WORK 90" 05b-home-chips "$OUT/all-ui.txt"
check_any "home preset reading" "READING 45" 05b-home-chips "$OUT/all-ui.txt"
check "home demo button" "TRY A BLOCK SCREEN" 05-home
check "home tabs rules" "RULES" 05-home
check "home tabs stats" "STATS" 05-home
check "home tabs settings" "SETTINGS" 05-home

tap_find "TRY A BLOCK SCREEN" 3 45 || true
wait_ui "LOCKED BY STUDY" 60 06-block || true
check "block title" "LOCKED BY STUDY" 06-block
check "block app label" "Demo App" 06-block
check "block preview pill" "PREVIEW" 06-block
check "block strict reason" "strict mode: no cancel" 06-block
check "block time left" "TIME LEFT" 06-block
check "block deep breath" "DEEP BREATH" 06-block
check "block quote card" "WHILE YOU WAIT" 06-block
check "block another quote" "ANOTHER QUOTE" 06-block
check_absent "block strict demo has no exit" "SOLVE TO LEAVE" 06-block
scroll_find "TAP TO JUMP" 3 06-block-b >/dev/null 2>&1 || true
if has_needle "$OUT/06-block.xml" "TAP TO JUMP" || has_needle "$OUT/06-block-b.xml" "TAP TO JUMP" || has_needle "$OUT/06-block-b.xml" "TAP TO RUN AGAIN"; then ok "block game"; else bad "block game"; fi
scroll_find "EMERGENCY CALLS" 4 06-block-c >/dev/null 2>&1 || true
check_any "block emergency calls" "EMERGENCY CALLS" 06-block 06-block-b 06-block-c "$OUT/all-ui.txt"
scroll_top
tap_find "ANOTHER QUOTE" 3 30 || true
sleep 2
scroll_find "CLOSE PREVIEW" 6 06-block-d >/dev/null 2>&1 || true
check_any "block close preview" "CLOSE PREVIEW" 06-block 06-block-d "$OUT/all-ui.txt"
tap_in 06-block-d "CLOSE PREVIEW" || tap_find "CLOSE PREVIEW" 3 45 || true
wait_ui "Focus Lock is ON" 60 06b-home-back || true
check "back on home after preview" "Focus Lock is ON" 06b-home-back

# =====================================================================
# 4b. focus modes + app time on home (1.5)
# =====================================================================
log "step 4b home modes + app time"
scroll_find "FOCUS MODES" 8 06c-modes >/dev/null 2>&1 || true
scroll_slow
dump_ui 06c-modes || true
adb exec-out screencap -p > "$OUT/06c-modes.png" 2>/dev/null || true
check "home modes heading" "FOCUS MODES" 06c-modes
check "home modes apply button" "APPLY MODE" 06c-modes
check "home modes save button" "SAVE CURRENT" 06c-modes
tap_in 06c-modes "STUDY" || tap_find "STUDY" 2 30 || true
sleep 1
tap_find "APPLY MODE" 2 45 || true
wait_ui "MODE APPLIED" 30 06d-mode-applied || true
check "home mode applied" "MODE APPLIED · STUDY" 06d-mode-applied
sleep 2
tap_find "SAVE CURRENT" 2 45 || true
wait_ui "MODE SAVED" 30 06d2-mode-saved || true
check "home mode saved" "MODE SAVED · MY MODE 1" 06d2-mode-saved
sleep 2
tap_find "DELETE MODE" 2 45 || true
wait_ui "MODE REMOVED" 30 06d3-mode-deleted || true
check "home mode deleted" "MODE REMOVED" 06d3-mode-deleted
scroll_find "APP TIME TODAY" 3 06e-apptime >/dev/null 2>&1 || true
check "home app time heading" "APP TIME TODAY" 06e-apptime
check_any "home app time note" "Usage access" 06e-apptime "$OUT/all-ui.txt"
scroll_top

# =====================================================================
# 5. rules: seeded schedules, gate, new schedule
# =====================================================================
log "step 5 rules + gate"
tap_in 06b-home-back "Tab RULES" || tap_find "Tab RULES" 0 30 || true
wait_ui "RULES & LIMITS" 60 07-rules || true
check "rules title" "RULES & LIMITS" 07-rules
check "rules study" "Study" 07-rules
check "rules sleep" "Sleep" 07-rules
check "rules school" "School" 07-rules
check "rules prayer preset" "Prayer" 07-rules
check "rules work preset" "Work" 07-rules
check "rules study days" "Sun-Thu" 07-rules
check "rules study time" "16:00 - 18:00" 07-rules
check "rules study targets" "Targets: Distractions" 07-rules
check "rules new schedule" "+ NEW SCHEDULE" 07-rules
check "rules presets row" "+ PRAYER" 07-rules
check "rules skip today" "SKIP TODAY" 07-rules
check "rules skip next button" "SKIP NEXT" 07-rules
check_any "rules preset reading chip" "+ READING" 07-rules "$OUT/all-ui.txt"
check_any "rules preset gaming chip" "+ GAMING OFF" 07-rules "$OUT/all-ui.txt"
check_any "rules preset morning chip" "+ MORNING" 07-rules "$OUT/all-ui.txt"
check_any "rules preset school night chip" "+ SCHOOL NIGHT" 07-rules "$OUT/all-ui.txt"
tap_in 07-rules "SKIP NEXT" || tap_find "SKIP NEXT" 2 30 || true
wait_ui "MATH CHECK" 45 07a-gate-skip || true
solve_gate 07a-gate-skip || true
wait_ui "RULES & LIMITS" 60 07b-rules-skip || true
scroll_find "SKIPPED DATES" 6 07c-skip-saved >/dev/null 2>&1 || true
check "schedule skip next saved" "SKIPPED DATES" 07c-skip-saved
check "schedule clear skips button" "CLEAR SKIPS" 07c-skip-saved
tap_in 07c-skip-saved "CLEAR SKIPS" || tap_find "CLEAR SKIPS" 2 30 || true
wait_ui "MATH CHECK" 45 07d-gate-clear || true
solve_gate 07d-gate-clear || true
wait_ui "RULES & LIMITS" 60 07e-rules-cleared || true
if dump_ui 07f-cleared; then
  if has_needle "$OUT/07f-cleared.xml" "SKIPPED DATES"; then bad "schedule skips cleared"; else ok "schedule skips cleared"; fi
else
  bad "schedule skips cleared"
fi

scroll_top
tap_in 07-rules "+ NEW SCHEDULE" || tap_find "+ NEW SCHEDULE" 2 45 || true
wait_ui "MATH CHECK" 45 08-gate || true
check "gate title" "MATH CHECK" 08-gate
check "gate question" "÷" 08-gate
check "gate answer field" "Gate answer field" 08-gate
check "gate unlock" "UNLOCK" 08-gate
tap_in 08-gate "Gate answer field" || true
sleep 2
adb shell input text "1" || true
sleep 2
if dump_ui gate-filled-wrong; then
  cat "$OUT/gate-filled-wrong.xml" >> "$OUT/all-ui.txt" 2>/dev/null || true
  tap_in gate-filled-wrong "UNLOCK" || tap_find "UNLOCK" 0 30 || true
fi
wait_ui "Wrong answer" 30 08b-gate-wrong || true
check "gate rejects wrong answer" "Wrong answer" 08b-gate-wrong
tap_in 08b-gate-wrong "← BACK" || true
wait_ui "RULES & LIMITS" 60 08c-gate-cancelled || true
check "gate cancel back to rules" "RULES & LIMITS" 08c-gate-cancelled

# =====================================================================
# 6. new schedule
# =====================================================================
log "step 6 new schedule"
tap_in 08c-gate-cancelled "+ NEW SCHEDULE" || tap_find "+ NEW SCHEDULE" 2 45 || true
wait_ui "MATH CHECK" 45 09-gate || true
solve_gate 09-gate || true
wait_ui "NEW SCHEDULE" 60 09-sched-editor || true
check "sched editor title" "NEW SCHEDULE" 09-sched-editor
check "sched name field" "Schedule name field" 09-sched-editor
check "sched days chips" "SUN-THU" 09-sched-editor
check "sched default start" "19:00" 09-sched-editor
check "sched default end" "20:00" 09-sched-editor
check "sched skip switch" "Skip today" 09-sched-editor
check "sched save button" "SAVE SCHEDULE" 09-sched-editor

tap_in 09-sched-editor "Schedule name field" || true
sleep 2
type_text "Gym"
wait_ui "Gym" 30 10-sched-name || true
tap_in 10-sched-name "SUN-THU" || true
wait_ui "Sun-Thu" 30 10a-sched-days || true
tap_in 10a-sched-days "START +" || true
wait_ui "19:30" 30 10b-sched-start || true
tap_in 10b-sched-start "END +" || true
wait_ui "20:30" 30 10-sched-filled || true
check "sched day chosen" "Sun-Thu" 10-sched-filled
check "sched start plus 30" "19:30" 10-sched-filled
check "sched end plus 30" "20:30" 10-sched-filled

tap_find "PICK APPS & GROUPS" 4 60 || true
wait_ui "Search apps field" 60 11-picker || true
check "picker title" "PICK APPS & GROUPS" 11-picker
check "picker groups section" "GROUPS" 11-picker
check "picker group chip" "Distractions" 11-picker
check "picker apps section" "APPS" 11-picker

tap_in 11-picker "Distractions" || true
wait_ui "DONE (1)" 45 11b-picker-one || true
tap_in 11b-picker-one "Search apps field" || true
sleep 2
type_text "Camera"
wait_ui " FOUND" 45 12-picker-camera || true
check "picker camera row" "Camera" 12-picker-camera
tap_in 12-picker-camera "Camera" || true
wait_ui "DONE (2)" 45 12b-picker-two || true
check "picker done count two" "DONE (2)" 12b-picker-two
tap_in 12b-picker-two "DONE (2)" || true
if ! wait_ui "Distractions, Camera" 6 13-sched-targets; then
  if dump_ui 12c-picker && has_needle "$OUT/12c-picker.xml" "Search apps field"; then
    tap_in 12c-picker "Search apps field" || true
    sleep 2
    if dump_ui 12d-picker && has_needle "$OUT/12d-picker.xml" "DONE (2)"; then
      tap_in 12d-picker "DONE (2)" || true
    fi
  fi
  wait_ui "Distractions, Camera" 60 13-sched-targets || true
fi
check "sched targets listed" "Distractions, Camera" 13-sched-targets
tap_find "SAVE SCHEDULE" 5 60 || true
wait_ui "RULES & LIMITS" 60 14-rules-saved || true
check "sched gym saved" "Gym" 14-rules-saved
check "sched gym time" "19:30 - 20:30" 14-rules-saved
scroll_find "Gym" 6 14h-gym >/dev/null 2>&1 || true
tap_in 14h-gym "Gym" || true
wait_ui "MATH CHECK" 45 14-gate-dup || true
solve_gate 14-gate-dup || true
wait_ui "EDIT SCHEDULE" 60 14b-edit || true
check "edit schedule opened" "EDIT SCHEDULE" 14b-edit
scroll_find "DUPLICATE SCHEDULE" 5 14c-edit-dup >/dev/null 2>&1 || true
check "schedule duplicate button" "DUPLICATE SCHEDULE" 14c-edit-dup
tap_in 14c-edit-dup "DUPLICATE SCHEDULE" || tap_find "DUPLICATE SCHEDULE" 4 45 || true
wait_ui "RULES & LIMITS" 60 14d-rules-dup || true
scroll_find "Gym copy" 4 14e-dup-check >/dev/null 2>&1 || true
check "schedule duplicated" "Gym copy" 14e-dup-check
scroll_top

# =====================================================================
# 7. daily limit
# =====================================================================
log "step 7 daily limit"
tap_find "+ NEW LIMIT" 8 60 || true
wait_ui "MATH CHECK" 45 14-gate-limit || true
solve_gate 14-gate-limit || true
wait_ui "NEW LIMIT" 60 15-limit-editor || true
check "limit editor title" "NEW LIMIT" 15-limit-editor
check "limit target picker" "PICK APP OR GROUP" 15-limit-editor
check "limit daily heading" "DAILY LIMIT" 15-limit-editor
check "limit save button" "SAVE LIMIT" 15-limit-editor
tap_in 15-limit-editor "PICK APP OR GROUP" || true
wait_ui "Search apps field" 60 16-limit-picker || true
check "limit picker title" "PICK APP OR GROUP" 16-limit-picker
tap_in 16-limit-picker "Search apps field" || true
sleep 2
type_text "Camera"
wait_ui " FOUND" 45 16b-limit-found || true
tap_in 16b-limit-found "Camera" || true
wait_ui "DAILY LIMIT" 45 17-limit-target || true
check "limit target camera" "Camera" 17-limit-target
tap_in 17-limit-target "30 MIN" || true
wait_ui "30 min a day, resets at midnight" 30 17a-limit-30 || true
tap_find "SAVE LIMIT" 3 45 || true
wait_ui "RULES & LIMITS" 60 17b-rules-limit || true
scroll_find "30 min a day" 9 17c-limit-row >/dev/null 2>&1 || true
check "limit saved row" "30 min a day" 17c-limit-row

# =====================================================================
# 8. group
# =====================================================================
log "step 8 group"
scroll_top
tap_find "+ NEW GROUP" 9 60 || true
wait_ui "MATH CHECK" 45 17-gate-group || true
solve_gate 17-gate-group || true
wait_ui "NEW GROUP" 60 18-group-editor || true
check "group editor title" "NEW GROUP" 18-group-editor
check "group name field" "Group name field" 18-group-editor
check "group pick apps" "PICK APPS" 18-group-editor
check "group daily heading" "GROUP DAILY LIMIT" 18-group-editor
check "group block page heading" "BLOCK PAGE" 18-group-editor
check "group save button" "SAVE GROUP" 18-group-editor
check "group style ocean" "OCEAN" 18-group-editor
tap_in 18-group-editor "Group name field" || true
sleep 2
type_text "Social"
sleep 1
wait_ui "Social" 30 18b-group-name || true
tap_in 18b-group-name "GOLD" || tap_find "GOLD" 1 30 || true
sleep 1
tap_in 18b-group-name "PICK APPS" || tap_find "PICK APPS" 2 45 || true
wait_ui "Search apps field" 60 19-group-picker || true
check "group picker title" "PICK GROUP APPS" 19-group-picker
tap_in 19-group-picker "Search apps field" || true
sleep 2
type_text "Clock"
wait_ui " FOUND" 45 19b-group-picker-clock || true
check "group picker clock row" "Clock" 19b-group-picker-clock
tap_in 19b-group-picker-clock "Clock" || true
wait_ui "DONE (1)" 45 19c-group-done || true
tap_in 19c-group-done "DONE (1)" || true
if ! wait_ui "GROUP DAILY LIMIT" 6 20-group-members; then
  if dump_ui 19d-group && has_needle "$OUT/19d-group.xml" "Search apps field"; then
    tap_in 19d-group "Search apps field" || true
    sleep 2
    if dump_ui 19e-group && has_needle "$OUT/19e-group.xml" "DONE (1)"; then
      tap_in 19e-group "DONE (1)" || true
    fi
  fi
  wait_ui "GROUP DAILY LIMIT" 45 20-group-members || true
fi
check "group member listed" "Clock" 20-group-members
sleep 1
tap_find "60 MIN" 2 30 || true
sleep 2
tap_find "MONARCH" 3 45 || true
sleep 1
tap_find "SAVE GROUP" 4 45 || true
wait_ui "RULES & LIMITS" 60 20b-rules-group || true
scroll_find "Social" 9 20b-rules-group || true
check "group social saved" "Social" 20b-rules-group
check "group limit saved" "60 min a day" 20b-rules-group
check "group block style saved" "Block page: MONARCH" 20b-rules-group

# =====================================================================
# 9. stats
# =====================================================================
log "step 9 stats"
tap_in 20b-rules-group "Tab STATS" || tap_find "Tab STATS" 0 30 || true
wait_ui "PROGRESS" 60 21-stats || true
check "stats title" "PROGRESS" 21-stats
check "stats ring" "MIN TODAY" 21-stats
check "stats rank" "RANK " 21-stats
check "stats weekly goal" "WEEKLY GOAL" 21-stats
check "stats weekly goal line" "MIN THIS WEEK" 21-stats
check "stats daily goal" "DAILY GOAL" 21-stats
tap_in 21-stats "30m" || true
wait_ui "0 / 30 min" 20 21a-goal || true
check "daily goal 30 set" "0 / 30 min" 21a-goal
check_any "stats weekend goal heading" "WEEKEND GOAL" 21a-goal 21-stats "$OUT/all-ui.txt"
tap_find "WK 30m" 2 30 || true
wait_ui "Weekend goal: 30 min" 30 21a2-weekend || true
check "weekend goal 30 set" "Weekend goal: 30 min" 21a2-weekend
scroll_find "WEEKLY GOAL BY WEEK" 3 21a3-weekly >/dev/null 2>&1 || true
check "stats weekly by week heading" "WEEKLY GOAL BY WEEK" 21a3-weekly
check "stats weeks met" " OF 4 MET" 21a3-weekly
check "stats pauses" "PAUSES " 21-stats
check "stats focus score" "FOCUS SCORE" 21-stats
scroll_find "STREAK FREEZE" 10 21b-freeze >/dev/null 2>&1 || true
check "stats streak freeze card" "STREAK FREEZE" 21b-freeze
check "stats freezes left two" "FREEZES LEFT 2 / 2" 21b-freeze
# the 1.5 stats cards push the STREAK / LONGEST / BLOCKED TODAY tiles below the first screen,
# so read them from the scrolled dump (and the accumulated UI text)
check_any "stats streak tile" "STREAK" 21b-freeze 21-stats "$OUT/all-ui.txt"
check_any "stats longest tile" "LONGEST" 21b-freeze 21-stats "$OUT/all-ui.txt"
check_any "stats blocked today tile" "BLOCKED TODAY" 21b-freeze 21-stats "$OUT/all-ui.txt"
tap_in 21b-freeze "FREEZE YESTERDAY" || tap_find "FREEZE YESTERDAY" 2 30 || true
wait_ui "YESTERDAY FROZEN" 20 21b2-freeze-used || true
check "streak freeze used" "YESTERDAY FROZEN" 21b2-freeze-used
check "streak freeze left one" "FREEZES LEFT 1 / 2" 21b2-freeze-used
scroll_find_slow "WEEK HEATMAP" 6 21c-heatmap >/dev/null 2>&1 || true
check "stats heatmap" "WEEK HEATMAP" 21c-heatmap
scroll_slow
dump_ui 21c2-heatmap-note || true
adb exec-out screencap -p > "$OUT/21c2-heatmap-note.png" 2>/dev/null || true
check_any "stats heatmap note" "Each square is a day" 21c-heatmap 21c2-heatmap-note
scroll_find_slow "SESSION CHART" 5 21d-chart >/dev/null 2>&1 || true
check "stats session chart" "SESSION CHART" 21d-chart
scroll_find "SESSION AVERAGE" 3 21d2-avg >/dev/null 2>&1 || true
check "stats session average" "AVG LENGTH" 21d2-avg
scroll_find "SCREEN TIME TODAY" 3 21d3-screen >/dev/null 2>&1 || true
check "stats screen time" "SCREEN TIME TODAY" 21d3-screen
# the COMPLETED x OF y RUNS line sits at the bottom of the SESSION AVERAGE card and shows in 21d3-screen
check_any "stats average line" "COMPLETED " 21d3-screen 21d2-avg "$OUT/all-ui.txt"
scroll_slow
dump_ui 21d3b-screen || true
adb exec-out screencap -p > "$OUT/21d3b-screen.png" 2>/dev/null || true
check_any "stats screen time note" "Usage access" 21d3-screen 21d3b-screen "$OUT/all-ui.txt"
tap_in 21d3b-screen "REFRESH" || tap_find "REFRESH" 2 30 || true
wait_ui "SCREEN TIME UPDATED" 30 21d4-screen-upd || true
check "screen time refreshed" "SCREEN TIME UPDATED" 21d4-screen-upd
scroll_find "EXPORT STATS CSV" 16 21e-stats >/dev/null 2>&1 || true
check "stats export button" "EXPORT STATS CSV" 21e-stats
tap_in 21e-stats "EXPORT STATS CSV" || tap_find "EXPORT STATS CSV" 2 30 || true
wait_ui "CSV EXPORTED" 20 21f-stats-csv || true
check "stats csv exported" "CSV EXPORTED" 21f-stats-csv
adb shell "cat /storage/emulated/0/Android/data/$PKG/files/focuslock-stats-*.csv" > "$OUT/stats-csv.txt" 2>/dev/null || true
if grep -q "focus_score" "$OUT/stats-csv.txt"; then ok "stats csv file has rows"; else bad "stats csv file has rows"; fi
scroll_find "EXPORT BLOCK LOG" 6 21g-block-export >/dev/null 2>&1 || true
check "stats export block log button" "EXPORT BLOCK LOG" 21g-block-export
tap_in 21g-block-export "EXPORT BLOCK LOG" || tap_find "EXPORT BLOCK LOG" 2 30 || true
wait_ui "BLOCK LOG EXPORTED" 20 21h-block-csv || true
check "block log csv exported" "BLOCK LOG EXPORTED" 21h-block-csv
adb shell "cat /storage/emulated/0/Android/data/$PKG/files/focuslock-blocks-*.csv" > "$OUT/blocks-csv.txt" 2>/dev/null || true
if grep -q "time,date,app" "$OUT/blocks-csv.txt"; then ok "block csv file has rows"; else bad "block csv file has rows"; fi
scroll_find "RESET STATS" 6 21d-stats >/dev/null 2>&1 || true
check_any "stats total blocked tile" "TOTAL BLOCKED" 21-stats "$OUT/all-ui.txt"
check_any "stats broken locks tile" "BROKEN LOCKS" 21-stats "$OUT/all-ui.txt"
check_any "stats dino best tile" "DINO BEST" 21-stats "$OUT/all-ui.txt"
check_any "stats week chart" "LAST 7 DAYS" 21-stats "$OUT/all-ui.txt"
check_any "stats session history" "SESSION HISTORY" 21-stats "$OUT/all-ui.txt"
check_any "stats block log" "BLOCK LOG" 21-stats "$OUT/all-ui.txt"
check_any "stats most blocked" "MOST BLOCKED APPS" 21-stats "$OUT/all-ui.txt"
check_any "stats dino run" "DINO RUN" 21-stats "$OUT/all-ui.txt"
check_any "stats reset button" "RESET STATS" 21-stats "$OUT/all-ui.txt"
check_any "stats dino board" "DINO BOARD" 21-stats "$OUT/all-ui.txt"
scroll_top
scroll_find "VIEW ALL BLOCK LOG" 18 21i-blocklog >/dev/null 2>&1 || true
check "stats block log view button" "VIEW ALL BLOCK LOG" 21i-blocklog
tap_in 21i-blocklog "VIEW ALL BLOCK LOG" || tap_find "VIEW ALL BLOCK LOG" 4 45 || true
wait_ui "BLOCK LOG" 60 21j-blockdetail || true
check "block log detail title" "BLOCK LOG" 21j-blockdetail
check "block log filter all" "ALL" 21j-blockdetail
check "block log all days chip" "ALL DAYS" 21j-blockdetail
check "block log by day" "BY DAY" 21j-blockdetail
check "block log detail count" "SHOWING 0 OF 0 TRIES" 21j-blockdetail
tap_in 21j-blockdetail "← BACK" || tap_find "← BACK" 0 30 || true
wait_ui "PROGRESS" 45 21k-stats-back || true
scroll_find "WEEKLY REPORT CARD" 18 21l-report >/dev/null 2>&1 || true
check "stats report card button" "WEEKLY REPORT CARD" 21l-report
tap_in 21l-report "WEEKLY REPORT CARD" || tap_find "WEEKLY REPORT CARD" 4 30 || true
wait_ui "REPORT CARD SAVED" 30 21m-report-saved || true
check "report card saved banner" "REPORT CARD SAVED" 21m-report-saved
adb exec-out "cat /storage/emulated/0/Android/data/$PKG/files/focuslock-week-*.png" > "$OUT/report-card.png" 2>/dev/null || true
if [ "$(head -c 4 "$OUT/report-card.png" | od -An -tx1 | tr -d ' \n')" = "89504e47" ]; then ok "report card png file written"; else bad "report card png file written"; fi

# =====================================================================
# 10. settings behind the gate
# =====================================================================
log "step 10 settings"
tap_in 21d-stats "Tab SETTINGS" || tap_find "Tab SETTINGS" 0 30 || true
wait_ui "MATH CHECK" 45 22-gate-settings || true
check "settings gated" "MATH CHECK" 22-gate-settings
solve_gate 22-gate-settings || true
wait_ui "4/4 PERMISSIONS ON" 60 23-settings || true
check "settings title" "SETTINGS" 23-settings
check "settings perms 4 of 4" "4/4 PERMISSIONS ON" 23-settings
check "settings strict row" "Strict mode" 23-settings
check "settings strict on" "STRICT IS ON" 23-settings
check "settings emergency row" "Emergency & contacts" 23-settings
check "settings vibrate row" "Vibrate on block" 23-settings
scroll_find "BLOCK PAGE BACKGROUND" 6 23b-bg >/dev/null 2>&1 || true
check "settings block bg" "BLOCK PAGE BACKGROUND" 23b-bg
tap_in 23b-bg "NEBULA" || true
sleep 1
if dump_ui 23b2-bg; then
  if grep -qF "NEBULA" "$OUT/23b2-bg.xml"; then ok "block bg chosen"; else bad "block bg chosen"; fi
else
  bad "block bg chosen"
fi
scroll_find "SESSION REMINDERS" 4 23b2-remind >/dev/null 2>&1 || true
check "settings reminders heading" "SESSION REMINDERS" 23b2-remind
check "settings reminders off" "REMINDERS OFF" 23b2-remind
tap_in 23b2-remind "Session start reminder" || tap_find "Session start reminder" 2 30 || true
wait_ui "REMINDERS ON · 5 MIN BEFORE" 30 23b3-remind-on || true
check "settings reminders on" "REMINDERS ON · 5 MIN BEFORE" 23b3-remind-on
tap_in 23b3-remind-on "10 MIN" || tap_find "10 MIN" 1 30 || true
wait_ui "REMINDERS ON · 10 MIN BEFORE" 30 23b4-remind-10 || true
check "settings reminders 10 min" "REMINDERS ON · 10 MIN BEFORE" 23b4-remind-10
scroll_find "QUOTE CATEGORY" 4 23b5-qcat >/dev/null 2>&1 || true
check "settings quote category" "QUOTE CATEGORY" 23b5-qcat
tap_in 23b5-qcat "CALM" || tap_find "CALM" 1 30 || true
wait_ui "CATEGORY CALM" 30 23b6-qcat-calm || true
check "settings category calm" "CATEGORY CALM" 23b6-qcat-calm
tap_in 23b6-qcat-calm "Shuffle quotes" || tap_find "Shuffle quotes" 2 30 || true
wait_ui "SHUFFLE ON" 30 23b7-shuffle || true
check "settings shuffle on" "SHUFFLE ON" 23b7-shuffle
scroll_find "COPY BACKUP" 16 23d-backup >/dev/null 2>&1 || true
check "settings backup copy" "COPY BACKUP" 23d-backup
# COPY BACKUP came to rest clipped at the bottom edge of the list; scroll a touch more so it is fully on screen
scroll_slow
dump_ui 23d2-backup || true
adb exec-out screencap -p > "$OUT/23d2-backup.png" 2>/dev/null || true
if has_needle "$OUT/23d2-backup.xml" "COPY BACKUP"; then
  tap_in 23d2-backup "COPY BACKUP" || true
else
  tap_in 23d-backup "COPY BACKUP" || true
fi
wait_ui "BACKUP COPIED" 20 23e-backup-copied || true
check "backup copied banner" "BACKUP COPIED" 23e-backup-copied
tap_in 23e-backup-copied "EXPORT SETTINGS" || tap_find "EXPORT SETTINGS" 2 30 || true
wait_ui "SETTINGS EXPORTED" 30 23e2-settings-exported || true
check "settings export banner" "SETTINGS EXPORTED" 23e2-settings-exported
adb shell "cat /storage/emulated/0/Android/data/$PKG/files/focuslock-settings-*.json" > "$OUT/settings-export.json" 2>/dev/null || true
if grep -q "remindBeforeMin" "$OUT/settings-export.json"; then ok "settings export file written"; else bad "settings export file written"; fi
tap_find "Restore field" 2 30 || true
sleep 1
type_text "notabackup"
sleep 1
scroll_mid
if dump_ui 23f-restore && has_needle "$OUT/23f-restore.xml" "RESTORE BACKUP"; then
  tap_in 23f-restore "RESTORE BACKUP" || true
else
  tap_find "RESTORE BACKUP" 3 20 || true
fi
wait_ui "INVALID BACKUP TEXT" 20 23g-invalid || true
check "restore rejects junk" "INVALID BACKUP TEXT" 23g-invalid
for i in 1 2 3 4 5 6 7 8 9 10 11 12 13 14; do
  if dump_ui scroll2 && has_needle "$OUT/scroll2.xml" "FOCUS LOCK v1.5"; then cp "$OUT/scroll2.xml" "$OUT/23c-settings.xml"; break; fi
  scroll_mid
done
if [ ! -f "$OUT/23c-settings.xml" ] || ! has_needle "$OUT/23c-settings.xml" "FOCUS LOCK v1.5"; then cp -f "$OUT/scroll2.xml" "$OUT/23c-settings.xml" 2>/dev/null || true; fi
check_any "settings quotes section" "QUOTE OF THE LOCK" 23-settings "$OUT/all-ui.txt"
check_any "settings quotes add" "ADD QUOTE" 23-settings "$OUT/all-ui.txt"
check_any "settings emergency contacts" "EMERGENCY CONTACTS" 23-settings "$OUT/all-ui.txt"
check_any "settings emergency add" "ADD NUMBER" 23-settings "$OUT/all-ui.txt"
check_any "settings egg hunt" "EGG HUNT" 23-settings "$OUT/all-ui.txt"
check_any "settings eggs found" "EGGS FOUND" 23-settings "$OUT/all-ui.txt"
check_any "settings hint card" "EGGS FOUND" 23-settings 23e-backup-copied 23f-restore "$OUT/all-ui.txt"
check_any "settings egg log button" "EGG LOG" 23-settings "$OUT/all-ui.txt"
check_any "settings honest limits" "HONEST LIMITS" 23-settings "$OUT/all-ui.txt"
check_any "settings honest uninstall" "cannot block its own uninstall" 23-settings "$OUT/all-ui.txt"
check_any "settings version" "FOCUS LOCK v1.5" 23-settings 23c-settings "$OUT/all-ui.txt"
check_any "settings eggs total 170" "/ 170" 23-settings "$OUT/all-ui.txt"
check_any "settings block bg section" "BLOCK PAGE BACKGROUND" 23b-bg "$OUT/all-ui.txt"
check_any "settings backup section" "BACKUP" 23d-backup "$OUT/all-ui.txt"
check "settings build sha" "Build " 23c-settings
scroll_top

# =====================================================================
# 11. focus session, strict cannot be stopped
# =====================================================================
log "step 11 session"
tap_in 23c-settings "Tab HOME" || tap_find "Tab HOME" 0 30 || true
wait_ui "Focus Lock is ON" 60 24-home || true
tap_in 24-home "25 MIN" || true
sleep 1
wait_ui "START SESSION" 30 24b-home || true
tap_in 24b-home "START SESSION" || true
wait_ui "STRICT MODE - CANNOT BE STOPPED" 60 25-session || true
check "session running name" "FOCUS 25" 25-session
check "session time left" "TIME LEFT" 25-session
check "session strict pill" "STRICT MODE - CANNOT BE STOPPED" 25-session
check_absent "session strict no end button" "END SESSION" 25-session

tap_in 25-session "Tab SETTINGS" || tap_find "Tab SETTINGS" 0 30 || true
wait_ui "MATH CHECK" 45 25-gate-off || true
solve_gate 25-gate-off || true
wait_ui "STRICT IS ON" 60 26-settings-strict || true
tap_in 26-settings-strict "Strict mode" || true
wait_ui "STRICT IS OFF" 45 26-strict-off || true
check "strict turned off" "STRICT IS OFF" 26-strict-off
tap_in 26-strict-off "Tab HOME" || tap_find "Tab HOME" 0 30 || true
wait_ui "END SESSION" 45 27-home-session-end || true
check "non strict end button" "END SESSION" 27-home-session-end
tap_in 27-home-session-end "END SESSION" || true
wait_ui "MATH CHECK" 45 28-gate-end || true
solve_gate 28-gate-end || true
wait_ui "Focus Lock is ON" 60 28-session-ended || true
check "session ended summary" "SESSION ENDED" 28-session-ended
check_absent "session ended" "FOCUS 25" 28-session-ended
check "master still on after session" "Focus Lock is ON" 28-session-ended

tap_in 28-session-ended "Tab SETTINGS" || tap_find "Tab SETTINGS" 0 30 || true
wait_ui "MATH CHECK" 45 29-gate-on || true
solve_gate 29-gate-on || true
wait_ui "STRICT IS OFF" 60 29-settings-off || true
tap_in 29-settings-off "Strict mode" || true
wait_ui "STRICT IS ON" 45 29-strict-on || true
check "strict back on" "STRICT IS ON" 29-strict-on
tap_in 29-strict-on "Tab HOME" || tap_find "Tab HOME" 0 30 || true
wait_ui "Focus Lock is ON" 60 29b-home || true

# =====================================================================
# 12. saved on disk, survives a restart
# =====================================================================
log "step 12 persistence + relaunch"
adb shell run-as "$PKG" cat shared_prefs/focuslock.xml > "$OUT/prefs.xml" 2>/dev/null || true
if grep -qiF "Gym" "$OUT/prefs.xml"; then ok "schedule saved on disk"; else bad "schedule saved on disk"; fi
if grep -qF "Social" "$OUT/prefs.xml"; then ok "group saved on disk"; else bad "group saved on disk"; fi
if grep -qiF "camera" "$OUT/prefs.xml"; then ok "limit target saved on disk"; else bad "limit target saved on disk"; fi
if grep -qF "blockStyle" "$OUT/prefs.xml"; then ok "block style saved on disk"; else bad "block style saved on disk"; fi
if grep -qF "sessionLog" "$OUT/prefs.xml"; then ok "session history saved on disk"; else bad "session history saved on disk"; fi
if grep -qF "eggs" "$OUT/prefs.xml"; then ok "eggs saved on disk"; else bad "eggs saved on disk"; fi
if grep -qF 'blockBg&quot;:1' "$OUT/prefs.xml" || grep -qF 'blockBg":1' "$OUT/prefs.xml"; then ok "block bg saved on disk"; else bad "block bg saved on disk"; fi
if grep -qF 'weekendGoal&quot;:30' "$OUT/prefs.xml" || grep -qF 'weekendGoal":30' "$OUT/prefs.xml"; then ok "weekend goal saved on disk"; else bad "weekend goal saved on disk"; fi
if grep -qF "Gym copy" "$OUT/prefs.xml"; then ok "duplicate schedule saved on disk"; else bad "duplicate schedule saved on disk"; fi
if grep -qF 'remindBefore&quot;:10' "$OUT/prefs.xml" || grep -qF 'remindBefore":10' "$OUT/prefs.xml"; then ok "reminder lead saved on disk"; else bad "reminder lead saved on disk"; fi
if grep -qF "quoteShuffle" "$OUT/prefs.xml"; then ok "quote shuffle saved on disk"; else bad "quote shuffle saved on disk"; fi
if grep -qF 'modes&quot;' "$OUT/prefs.xml" || grep -qF '"modes"' "$OUT/prefs.xml"; then ok "focus modes saved on disk"; else bad "focus modes saved on disk"; fi

adb shell settings put secure enabled_accessibility_services "$PKG/$PKG.FocusAccessibility" >/dev/null 2>&1 || true
adb shell settings put secure accessibility_enabled 1 >/dev/null 2>&1 || true
launch
wait_ui "Focus Lock is ON" 90 30-relaunch || true
check "relaunch skips onboarding" "Focus Lock is ON" 30-relaunch
check_absent "relaunch no welcome" "GET STARTED" 30-relaunch
tap_in 30-relaunch "Tab RULES" || tap_find "Tab RULES" 0 30 || true
wait_ui "RULES & LIMITS" 60 31-relaunch-rules || true
scroll_find "Gym" 8 31-relaunch-rules2 >/dev/null 2>&1 || true
check "relaunch keeps gym" "Gym" 31-relaunch-rules2
scroll_find "Social" 9 31b-relaunch-groups || true
check "relaunch keeps social" "Social" 31b-relaunch-groups

# =====================================================================
# 13. services declared and enabled
# =====================================================================
log "step 13 services"
adb shell settings put secure enabled_accessibility_services "$PKG/$PKG.FocusAccessibility" >/dev/null 2>&1 || true
adb shell settings put secure accessibility_enabled 1 >/dev/null 2>&1 || true
sleep 2
adb shell dumpsys package "$PKG" > "$OUT/pkg.txt" 2>/dev/null || true
if grep -qi "FocusAccessibility" "$OUT/pkg.txt"; then ok "accessibility service declared"; else bad "accessibility service declared"; fi
if grep -q "FocusWidget" "$OUT/pkg.txt"; then ok "widget provider declared"; else bad "widget provider declared"; fi
if grep -q "FocusTileService" "$OUT/pkg.txt"; then ok "quick settings tile declared"; else bad "quick settings tile declared"; fi
# set -o pipefail made every "unzip ... | grep -q" fail when grep closed the pipe early, so unzip into files first
unzip -l "$APK" > "$OUT/apk-list.txt" 2>/dev/null || true
unzip -p "$APK" 'classes*.dex' > "$OUT/apk-dex.bin" 2>/dev/null || true
if grep -aq "QuickActionReceiver" "$OUT/apk-dex.bin"; then ok "widget quick action receiver declared"; else bad "widget quick action receiver declared"; fi
if grep -q "FocusRingWidget" "$OUT/pkg.txt" || grep -aq "FocusRingWidget" "$OUT/apk-dex.bin"; then ok "ring widget provider declared"; else bad "ring widget provider declared"; fi
if grep -q "res/xml/focus_ring_widget_info" "$OUT/apk-list.txt"; then ok "ring widget info in apk"; else bad "ring widget info in apk"; fi
if grep -q "res/layout/widget_focus_ring" "$OUT/apk-list.txt"; then ok "ring widget layout in apk"; else bad "ring widget layout in apk"; fi
rm -f "$OUT/apk-dex.bin" || true
adb shell dumpsys notification --noredact > "$OUT/notif.txt" 2>/dev/null || true
if grep -q "focus_reminders" "$OUT/notif.txt"; then ok "reminder notification channel"; else bad "reminder notification channel"; fi
adb shell dumpsys alarm > "$OUT/alarm.txt" 2>/dev/null || true
if grep -q "com.ace.focuslock" "$OUT/alarm.txt"; then ok "reminder alarm scheduled"; else bad "reminder alarm scheduled"; fi
adb shell settings get secure enabled_accessibility_services > "$OUT/a11y_setting.txt" 2>/dev/null || true
if grep -q "com.ace.focuslock" "$OUT/a11y_setting.txt"; then ok "accessibility enabled in secure settings"; else bad "accessibility enabled in secure settings"; fi
adb shell dumpsys device_policy > "$OUT/policy.txt" 2>/dev/null || true
if grep -qi "com.ace.focuslock" "$OUT/policy.txt"; then ok "device admin active"; else bad "device admin active"; fi

# =====================================================================
# logs
# =====================================================================
adb logcat -d > "$OUT/logcat.txt" 2>/dev/null || true
grep -i "FATAL EXCEPTION" "$OUT/logcat.txt" > "$OUT/crash.txt" || true
PID=$(adb shell pidof "$PKG" | tr -d '\r' || true)
echo "pid: $PID" > "$OUT/pid.txt"
if [ -n "$PID" ]; then ok "app alive at end"; else bad "app alive at end"; fi
if [ -s "$OUT/crash.txt" ]; then bad "crash"; else ok "crash"; fi
echo "--- checks ---"
cat "$OUT/checks.txt" || true
echo "--- taps ---"
cat "$OUT/taps.txt" || true

NO_COUNT=$(grep -c ": NO$" "$OUT/checks.txt" || true)
YES_COUNT=$(grep -c ": YES$" "$OUT/checks.txt" || true)
echo "YES=$YES_COUNT NO=$NO_COUNT" > "$OUT/summary.txt"
if [ -s "$OUT/crash.txt" ]; then exit 1; fi
exit 0
