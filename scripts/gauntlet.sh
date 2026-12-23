#!/usr/bin/env bash
# Focus Lock Gauntlet. Wait-driven so it survives a slow (software emulated) phone:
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
ok() { echo "$1: YES" >> "$OUT/checks.txt"; }
bad() { echo "$1: NO" >> "$OUT/checks.txt"; }

check() { # name needle file
  if grep -qF -- "$2" "$OUT/$3" 2>/dev/null; then ok "$1"; else bad "$1"; fi
}
check_any() { # name needle file...
  local name="$1" needle="$2"; shift 2
  local f
  for f in "$@"; do
    if grep -qF -- "$needle" "$f" 2>/dev/null; then ok "$name"; return 0; fi
  done
  bad "$name"
}
check_absent() { # name needle file
  if grep -qF -- "$2" "$OUT/$3" 2>/dev/null; then bad "$1"; else ok "$1"; fi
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
    for cand in (txt, desc):
        if not cand:
            continue
        if cand == want:
            if best_exact is None or area > best_exact[0]:
                best_exact = (area, cx, cy)
        if mode != 'exact' and want.lower() in cand.lower():
            if best_any is None or area > best_any[0]:
                best_any = (area, cx, cy)
best = best_exact if best_exact is not None else (best_any if mode != 'exact' else None)
if best is not None:
    print(f"{best[1]} {best[2]}")
PY
}

hide_kb() {
  if adb shell dumpsys input_method 2>/dev/null | grep -q "mInputShown=true"; then
    adb shell input keyevent 4 || true
    sleep 2
  fi
  return 0
}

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
  local needle="$1" secs="${2:-240}" outname="$3"
  local start now
  start=$(date +%s)
  while :; do
    if dump_ui wait; then
      cat "$OUT/wait.xml" >> "$OUT/all-ui.txt" 2>/dev/null || true
      if dismiss_anr "$OUT/wait.xml"; then
        sleep 2
        continue
      fi
      if grep -qF -- "$needle" "$OUT/wait.xml"; then
        cp "$OUT/wait.xml" "$OUT/$outname.xml"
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
  sleep 2
}

scroll_top() {
  local i
  for i in 1 2 3; do
    adb shell input swipe $((W / 2)) $((H * 30 / 100)) $((W / 2)) $((H * 80 / 100)) 300 || true
    sleep 1
  done
  sleep 1
}

tap_find() { # want [scrolls] [secs]
  local want="$1" scrolls="${2:-3}" secs="${3:-150}"
  local start now tries=0 c
  start=$(date +%s)
  while :; do
    if dump_ui find; then
      cat "$OUT/find.xml" >> "$OUT/all-ui.txt" 2>/dev/null || true
      if dismiss_anr "$OUT/find.xml"; then sleep 2; continue; fi
      if grep -qF -- "$want" "$OUT/find.xml"; then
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

scroll_find() { # needle maxscrolls outname
  local needle="$1" maxs="${2:-5}" outname="$3" i
  for i in $(seq 0 "$maxs"); do
    if dump_ui scroll; then
      cat "$OUT/scroll.xml" >> "$OUT/all-ui.txt" 2>/dev/null || true
      if dismiss_anr "$OUT/scroll.xml"; then sleep 2; continue; fi
      if grep -qF -- "$needle" "$OUT/scroll.xml"; then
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
  hide_kb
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
wait_ui "GET STARTED" 480 01-welcome || true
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
wait_ui "PERMISSIONS" 300 02-perms-off || true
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

if ! wait_ui "4/4 PERMISSIONS ON" 45 03-perms-on; then
  log "perms not refreshed yet, bringing the app back to front"
  adb shell am start -n "$PKG/.MainActivity" >/dev/null 2>&1 || true
  wait_ui "4/4 PERMISSIONS ON" 150 03-perms-on || true
fi
check "perms 4 of 4" "4/4 PERMISSIONS ON" 03-perms-on
check "perms ready text" "Blocking works" 03-perms-on
tap_in 03-perms-on "CONTINUE" || true

# =====================================================================
# 3. onboarding app picker
# =====================================================================
log "step 3 onboarding picker"
wait_ui "PICK YOUR DISTRACTIONS" 300 04-pick || true
check "pick title" "PICK YOUR DISTRACTIONS" 04-pick
check "pick search" "Search apps field" 04-pick
check "pick skip" "SKIP FOR NOW" 04-pick

if ! ( tap_in 04-pick "Search apps field" || true
  sleep 2
  adb shell input text "Camera" || true
  sleep 2
  adb shell input keyevent 66 || true
  sleep 1
  wait_ui " FOUND" 120 04b-pick-camera && grep -qF -- "Camera" "$OUT/04b-pick-camera.xml" ); then
  log "Camera not listed first try; trying Clock"
  tap_in 04-pick "Search apps field" || true
  sleep 2
  adb shell input keyevent 123 || true
  for _i in 1 2 3 4 5 6 7 8 9 10 11 12; do adb shell input keyevent 67 || true; done
  adb shell input text "Clock" || true
  sleep 2
  adb shell input keyevent 66 || true
  wait_ui " FOUND" 120 04b-pick-camera || true
fi
check "pick camera row" "Camera" 04b-pick-camera
tap_in 04b-pick-camera "Camera" || true
wait_ui "LOCK THESE APPS (1)" 150 04c-pick-selected || true
check "pick lock button" "LOCK THESE APPS (1)" 04c-pick-selected
tap_in 04c-pick-selected "LOCK THESE APPS (1)" || true

# =====================================================================
# 4. home + demo block screen
# =====================================================================
log "step 4 home + demo block"
wait_ui "Focus Lock is ON" 300 05-home || true
check "home title" "FOCUS LOCK" 05-home
check "home master on" "Focus Lock is ON" 05-home
check_absent "home no locking off warning" "LOCKING IS OFF" 05-home
check "home ring label" "MIN TODAY" 05-home
check "home session button" "START SESSION" 05-home
check "home duration 25" "25 MIN" 05-home
check "home demo button" "TRY A BLOCK SCREEN" 05-home
check "home tabs rules" "RULES" 05-home
check "home tabs stats" "STATS" 05-home
check "home tabs settings" "SETTINGS" 05-home

tap_find "TRY A BLOCK SCREEN" 3 120 || true
wait_ui "LOCKED BY STUDY" 240 06-block || true
check "block title" "LOCKED BY STUDY" 06-block
check "block app label" "Demo App" 06-block
check "block preview pill" "PREVIEW" 06-block
check "block strict reason" "strict mode: no cancel" 06-block
check "block time left" "TIME LEFT" 06-block
check "block quote card" "WHILE YOU WAIT" 06-block
check "block another quote" "ANOTHER QUOTE" 06-block
check "block game" "TAP TO JUMP" 06-block
check "block close preview" "CLOSE PREVIEW" 06-block
check_absent "block strict demo has no exit" "SOLVE TO LEAVE" 06-block
tap_find "ANOTHER QUOTE" 0 60 || true
sleep 3
tap_find "CLOSE PREVIEW" 3 120 || true
wait_ui "Focus Lock is ON" 240 06b-home-back || true
check "back on home after preview" "Focus Lock is ON" 06b-home-back

# =====================================================================
# 5. rules: seeded schedules, gate, new schedule
# =====================================================================
log "step 5 rules + gate"
tap_in 06b-home-back "RULES" || true
wait_ui "RULES & LIMITS" 240 07-rules || true
check "rules title" "RULES & LIMITS" 07-rules
check "rules study" "Study" 07-rules
check "rules sleep" "Sleep" 07-rules
check "rules school" "School" 07-rules
check "rules study days" "Sun-Thu" 07-rules
check "rules study time" "16:00 - 18:00" 07-rules
check "rules study targets" "Targets: Distractions" 07-rules
check "rules new schedule" "+ NEW SCHEDULE" 07-rules

tap_in 07-rules "+ NEW SCHEDULE" || tap_find "+ NEW SCHEDULE" 3 90 || true
wait_ui "MATH CHECK" 180 08-gate || true
check "gate title" "MATH CHECK" 08-gate
check "gate question" "÷" 08-gate
check "gate answer field" "Gate answer field" 08-gate
check "gate unlock" "UNLOCK" 08-gate
tap_in 08-gate "Gate answer field" || true
sleep 2
adb shell input text "1" || true
sleep 2
hide_kb
tap_find "UNLOCK" 0 60 || true
wait_ui "Wrong answer" 120 08b-gate-wrong || true
check "gate rejects wrong answer" "Wrong answer" 08b-gate-wrong
tap_in 08b-gate-wrong "← BACK" || true
wait_ui "RULES & LIMITS" 240 08c-gate-cancelled || true
check "gate cancel back to rules" "RULES & LIMITS" 08c-gate-cancelled

# =====================================================================
# 6. new schedule
# =====================================================================
log "step 6 new schedule"
tap_in 08c-gate-cancelled "+ NEW SCHEDULE" || tap_find "+ NEW SCHEDULE" 3 90 || true
wait_ui "MATH CHECK" 180 09-gate || true
solve_gate 09-gate || true
wait_ui "NEW SCHEDULE" 240 09-sched-editor || true
check "sched editor title" "NEW SCHEDULE" 09-sched-editor
check "sched name field" "Schedule name field" 09-sched-editor
check "sched days chips" "SUN-THU" 09-sched-editor
check "sched default start" "19:00" 09-sched-editor
check "sched default end" "20:00" 09-sched-editor
check "sched save button" "SAVE SCHEDULE" 09-sched-editor

tap_in 09-sched-editor "Schedule name field" || true
sleep 2
adb shell input text "Gym" || true
sleep 2
adb shell input keyevent 66 || true
sleep 1
hide_kb
wait_ui "Gym" 120 10-sched-name || true
tap_in 10-sched-name "SUN-THU" || true
wait_ui "Sun-Thu" 120 10a-sched-days || true
tap_in 10a-sched-days "START +" || true
wait_ui "19:30" 120 10b-sched-start || true
tap_in 10b-sched-start "END +" || true
wait_ui "20:30" 120 10-sched-filled || true
check "sched day chosen" "Sun-Thu" 10-sched-filled
check "sched start plus 30" "19:30" 10-sched-filled
check "sched end plus 30" "20:30" 10-sched-filled

tap_find "PICK APPS & GROUPS" 4 150 || true
wait_ui "Search apps field" 180 11-picker || true
check "picker title" "PICK APPS & GROUPS" 11-picker
check "picker groups section" "GROUPS" 11-picker
check "picker group chip" "Distractions" 11-picker
check "picker apps section" "APPS" 11-picker

tap_in 11-picker "Distractions" || true
wait_ui "DONE (1)" 120 11b-picker-one || true
tap_in 11b-picker-one "Search apps field" || true
sleep 2
adb shell input text "Camera" || true
sleep 2
adb shell input keyevent 66 || true
sleep 1
wait_ui " FOUND" 120 12-picker-camera || true
check "picker camera row" "Camera" 12-picker-camera
tap_in 12-picker-camera "Camera" || true
wait_ui "DONE (2)" 150 12b-picker-two || true
check "picker done count two" "DONE (2)" 12b-picker-two
tap_in 12b-picker-two "DONE (2)" || true
wait_ui "Distractions, Camera" 180 13-sched-targets || true
check "sched targets listed" "Distractions, Camera" 13-sched-targets
tap_find "SAVE SCHEDULE" 5 150 || true
wait_ui "RULES & LIMITS" 240 14-rules-saved || true
check "sched gym saved" "Gym" 14-rules-saved
check "sched gym time" "19:30 - 20:30" 14-rules-saved

# =====================================================================
# 7. daily limit
# =====================================================================
log "step 7 daily limit"
tap_find "+ NEW LIMIT" 6 150 || true
wait_ui "MATH CHECK" 180 14-gate-limit || true
solve_gate 14-gate-limit || true
wait_ui "NEW LIMIT" 240 15-limit-editor || true
check "limit editor title" "NEW LIMIT" 15-limit-editor
check "limit target picker" "PICK APP OR GROUP" 15-limit-editor
check "limit daily heading" "DAILY LIMIT" 15-limit-editor
check "limit save button" "SAVE LIMIT" 15-limit-editor
tap_in 15-limit-editor "PICK APP OR GROUP" || true
wait_ui "Search apps field" 180 16-limit-picker || true
check "limit picker title" "PICK APP OR GROUP" 16-limit-picker
tap_in 16-limit-picker "Search apps field" || true
sleep 2
adb shell input text "Camera" || true
sleep 2
adb shell input keyevent 66 || true
sleep 1
wait_ui " FOUND" 120 16b-limit-found || true
tap_in 16b-limit-found "Camera" || true
wait_ui "DAILY LIMIT" 180 17-limit-target || true
check "limit target camera" "Camera" 17-limit-target
tap_in 17-limit-target "30 MIN" || true
wait_ui "30 min a day, resets at midnight" 120 17a-limit-30 || true
tap_find "SAVE LIMIT" 3 120 || true
wait_ui "RULES & LIMITS" 240 17b-rules-limit || true
check "limit saved row" "30 min a day" 17b-rules-limit

# =====================================================================
# 8. group
# =====================================================================
log "step 8 group"
scroll_top
tap_find "+ NEW GROUP" 6 150 || true
wait_ui "MATH CHECK" 180 17-gate-group || true
solve_gate 17-gate-group || true
wait_ui "NEW GROUP" 240 18-group-editor || true
check "group editor title" "NEW GROUP" 18-group-editor
check "group name field" "Group name field" 18-group-editor
check "group pick apps" "PICK APPS" 18-group-editor
check "group daily heading" "GROUP DAILY LIMIT" 18-group-editor
check "group save button" "SAVE GROUP" 18-group-editor
tap_in 18-group-editor "Group name field" || true
sleep 2
adb shell input text "Social" || true
sleep 2
adb shell input keyevent 66 || true
sleep 1
hide_kb
wait_ui "Social" 120 18b-group-name || true
tap_find "GOLD" 2 90 || true
sleep 2
tap_find "PICK APPS" 2 90 || true
wait_ui "Search apps field" 180 19-group-picker || true
check "group picker title" "PICK GROUP APPS" 19-group-picker
tap_in 19-group-picker "Search apps field" || true
sleep 2
adb shell input text "Clock" || true
sleep 2
adb shell input keyevent 66 || true
sleep 1
wait_ui " FOUND" 120 19b-group-picker-clock || true
check "group picker clock row" "Clock" 19b-group-picker-clock
tap_in 19b-group-picker-clock "Clock" || true
wait_ui "DONE (1)" 150 19c-group-done || true
tap_in 19c-group-done "DONE (1)" || true
wait_ui "GROUP DAILY LIMIT" 180 20-group-members || true
check "group member listed" "Clock" 20-group-members
tap_find "60 MIN" 2 90 || true
sleep 3
tap_find "SAVE GROUP" 3 120 || true
wait_ui "RULES & LIMITS" 240 20b-rules-group || true
scroll_find "Social" 6 20b-rules-group || true
check "group social saved" "Social" 20b-rules-group
check "group limit saved" "60 min a day" 20b-rules-group

# =====================================================================
# 9. stats
# =====================================================================
log "step 9 stats"
tap_in 20b-rules-group "STATS" || tap_find "STATS" 0 60 || true
wait_ui "PROGRESS" 240 21-stats || true
check "stats title" "PROGRESS" 21-stats
check "stats ring" "MIN TODAY" 21-stats
check "stats streak tile" "STREAK" 21-stats
check "stats longest tile" "LONGEST" 21-stats
check "stats blocked today tile" "BLOCKED TODAY" 21-stats
check "stats total blocked tile" "TOTAL BLOCKED" 21-stats
check "stats broken locks tile" "BROKEN LOCKS" 21-stats
check "stats dino best tile" "DINO BEST" 21-stats
scroll_find "RESET STATS" 6 21d-stats >/dev/null 2>&1 || true
check_any "stats week chart" "LAST 7 DAYS" "$OUT/21-stats.xml" "$OUT/all-ui.txt"
check_any "stats most blocked" "MOST BLOCKED APPS" "$OUT/21-stats.xml" "$OUT/all-ui.txt"
check_any "stats dino run" "DINO RUN" "$OUT/21-stats.xml" "$OUT/all-ui.txt"
check_any "stats reset button" "RESET STATS" "$OUT/21-stats.xml" "$OUT/all-ui.txt"

# =====================================================================
# 10. settings behind the gate
# =====================================================================
log "step 10 settings"
tap_in 21d-stats "SETTINGS" || tap_find "SETTINGS" 0 60 || true
wait_ui "MATH CHECK" 180 22-gate-settings || true
check "settings gated" "MATH CHECK" 22-gate-settings
solve_gate 22-gate-settings || true
wait_ui "4/4 PERMISSIONS ON" 240 23-settings || true
check "settings title" "SETTINGS" 23-settings
check "settings perms 4 of 4" "4/4 PERMISSIONS ON" 23-settings
check "settings strict row" "Strict mode" 23-settings
check "settings strict on" "STRICT IS ON" 23-settings
check "settings emergency row" "Emergency & contacts" 23-settings
check "settings vibrate row" "Vibrate on block" 23-settings
scroll_find "FOCUS LOCK v1.0" 5 23c-settings || true
check_any "settings honest limits" "HONEST LIMITS" "$OUT/23-settings.xml" "$OUT/all-ui.txt"
check_any "settings honest uninstall" "cannot block its own uninstall" "$OUT/23-settings.xml" "$OUT/all-ui.txt"
check_any "settings version" "FOCUS LOCK v1.0" "$OUT/23-settings.xml" "$OUT/all-ui.txt"
check_any "settings build sha" "Build " "$OUT/23-settings.xml" "$OUT/all-ui.txt"
scroll_top

# =====================================================================
# 11. focus session, strict cannot be stopped
# =====================================================================
log "step 11 session"
tap_in 23c-settings "HOME" || tap_find "HOME" 0 60 || true
wait_ui "Focus Lock is ON" 180 24-home || true
tap_in 24-home "25 MIN" || true
sleep 2
wait_ui "START SESSION" 120 24b-home || true
tap_in 24b-home "START SESSION" || true
wait_ui "STRICT MODE - CANNOT BE STOPPED" 240 25-session || true
check "session running name" "FOCUS 25" 25-session
check "session time left" "TIME LEFT" 25-session
check "session strict pill" "STRICT MODE - CANNOT BE STOPPED" 25-session
check_absent "session strict no end button" "END SESSION" 25-session

tap_in 25-session "SETTINGS" || tap_find "SETTINGS" 0 60 || true
wait_ui "MATH CHECK" 180 25-gate-off || true
solve_gate 25-gate-off || true
wait_ui "STRICT IS ON" 240 26-settings-strict || true
tap_in 26-settings-strict "Strict mode" || true
wait_ui "STRICT IS OFF" 180 26-strict-off || true
check "strict turned off" "STRICT IS OFF" 26-strict-off
tap_in 26-strict-off "HOME" || tap_find "HOME" 0 60 || true
wait_ui "END SESSION" 180 27-home-session-end || true
check "non strict end button" "END SESSION" 27-home-session-end
tap_in 27-home-session-end "END SESSION" || true
wait_ui "MATH CHECK" 180 28-gate-end || true
solve_gate 28-gate-end || true
wait_ui "Focus Lock is ON" 240 28-session-ended || true
check_absent "session ended" "FOCUS 25" 28-session-ended
check "master still on after session" "Focus Lock is ON" 28-session-ended

tap_in 28-session-ended "SETTINGS" || tap_find "SETTINGS" 0 60 || true
wait_ui "MATH CHECK" 180 29-gate-on || true
solve_gate 29-gate-on || true
wait_ui "STRICT IS OFF" 240 29-settings-off || true
tap_in 29-settings-off "Strict mode" || true
wait_ui "STRICT IS ON" 180 29-strict-on || true
check "strict back on" "STRICT IS ON" 29-strict-on
tap_in 29-strict-on "HOME" || tap_find "HOME" 0 60 || true
wait_ui "Focus Lock is ON" 180 29b-home || true

# =====================================================================
# 12. saved on disk, survives a restart
# =====================================================================
log "step 12 persistence + relaunch"
adb shell run-as "$PKG" cat shared_prefs/focuslock.xml > "$OUT/prefs.xml" 2>/dev/null || true
if grep -qF "Gym" "$OUT/prefs.xml"; then ok "schedule saved on disk"; else bad "schedule saved on disk"; fi
if grep -qF "Social" "$OUT/prefs.xml"; then ok "group saved on disk"; else bad "group saved on disk"; fi
if grep -qF "Camera" "$OUT/prefs.xml"; then ok "limit target saved on disk"; else bad "limit target saved on disk"; fi

launch
wait_ui "Focus Lock is ON" 480 30-relaunch || true
check "relaunch skips onboarding" "Focus Lock is ON" 30-relaunch
check_absent "relaunch no welcome" "GET STARTED" 30-relaunch
tap_in 30-relaunch "RULES" || tap_find "RULES" 0 60 || true
wait_ui "RULES & LIMITS" 240 31-relaunch-rules || true
check "relaunch keeps gym" "Gym" 31-relaunch-rules
scroll_find "Social" 6 31b-relaunch-groups || true
check "relaunch keeps social" "Social" 31b-relaunch-groups

# =====================================================================
# 13. services declared and enabled
# =====================================================================
log "step 13 services"
adb shell dumpsys package "$PKG" > "$OUT/pkg.txt" 2>/dev/null || true
if grep -qi "FocusAccessibility" "$OUT/pkg.txt"; then ok "accessibility service declared"; else bad "accessibility service declared"; fi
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
