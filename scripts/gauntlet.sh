#!/usr/bin/env bash
set -uo pipefail

OUT=gauntlet
APK=gauntlet-apk/focuslock.apk
PKG=com.ace.focuslock

adb() { timeout "${ADB_TIMEOUT:-45}" adb "$@"; }

mkdir -p "$OUT"
ADB_TIMEOUT=90 adb wait-for-device
adb shell input keyevent 82 || true
adb shell settings put global hide_error_dialogs 1 || true
adb shell wm size 1080x2340 > "$OUT/wmsize.txt" 2>&1 || true
sleep 2
ADB_TIMEOUT=300 adb install -r "$APK" > "$OUT/install.txt" 2>&1 || { cat "$OUT/install.txt"; exit 1; }
adb shell pm clear "$PKG" > "$OUT/clear.txt" 2>&1 || true
adb shell pm grant "$PKG" android.permission.POST_NOTIFICATIONS >/dev/null 2>&1 || true
adb logcat -c || true
sleep 3

SIZE=$(adb shell wm size | tr -d '\r' | grep -o '[0-9]*x[0-9]*' | tail -1)
W=${SIZE%x*}
H=${SIZE#*x}
echo "screen ${W}x${H}" > "$OUT/screen.txt"
: > "$OUT/checks.txt"
: > "$OUT/taps.txt"

check() {
  local name="$1" needle="$2" file="$3"
  if grep -qF -- "$needle" "$file" 2>/dev/null; then
    echo "$name: YES" >> "$OUT/checks.txt"
  else
    echo "$name: NO" >> "$OUT/checks.txt"
  fi
}

check_absent() {
  local name="$1" needle="$2" file="$3"
  if grep -qF -- "$needle" "$file" 2>/dev/null; then
    echo "$name: NO" >> "$OUT/checks.txt"
  else
    echo "$name: YES" >> "$OUT/checks.txt"
  fi
}

check_any() {
  local name="$1" needle="$2"; shift 2
  if grep -qF -- "$needle" "$@" 2>/dev/null; then
    echo "$name: YES" >> "$OUT/checks.txt"
  else
    echo "$name: NO" >> "$OUT/checks.txt"
  fi
}

launch() {
  adb shell am force-stop "$PKG" || true
  sleep 1
  adb shell am start -W -n "$PKG/.MainActivity" "$@" > "$OUT/last_start.txt" 2>&1 || true
}

shot() {
  sleep "$2"
  adb exec-out screencap -p > "$OUT/$1.png" 2>/dev/null || true
  if [ ! -s "$OUT/$1.png" ]; then
    rm -f "$OUT/$1.png"
    timeout 20 adb emu screenrecord screenshot "$(pwd)/$OUT/$1.png" >/dev/null 2>&1 || true
  fi
  if [ ! -s "$OUT/$1.png" ]; then
    sleep 2
    adb exec-out screencap -p > "$OUT/$1.png" 2>/dev/null || true
  fi
  echo "shot $1"
}

dump_ui() {
  rm -f "$OUT/$1.xml"
  adb shell rm -f /sdcard/ui.xml >/dev/null 2>&1 || true
  for _i in 1 2 3; do
    adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1 || true
    adb pull /sdcard/ui.xml "$OUT/$1.xml" >/dev/null 2>&1 || true
    if [ -s "$OUT/$1.xml" ]; then return 0; fi
    sleep 2
  done
}

scroll_down() {
  adb shell input swipe $((W / 2)) $((H * 74 / 100)) $((W / 2)) $((H * 30 / 100)) 320 || true
  sleep 2
}

scroll_top() {
  for _i in 1 2 3; do
    adb shell input swipe $((W / 2)) $((H * 34 / 100)) $((W / 2)) $((H * 86 / 100)) 250 || true
  done
  sleep 2
}

tap_text() {
  local want="$1"
  local mode="${2:-exact}"
  dump_ui last
  local coords
  coords=$(python3 - "$OUT/last.xml" "$want" "$mode" "$H" "$W" <<'PY'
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
)
  coords=$(echo "$coords" | tr -d '\r' | tail -1)
  if [ -n "$coords" ]; then
    adb shell input tap $coords
    sleep 1
    echo "tapped [$want] at $coords" | tee -a "$OUT/taps.txt"
    return 0
  else
    echo "NOT FOUND: [$want]" | tee -a "$OUT/taps.txt"
    return 1
  fi
}

tap_scroll() {
  local want="$1" tries="${2:-4}"
  for _j in $(seq 1 "$tries"); do
    if tap_text "$want" exact; then return 0; fi
    scroll_down
  done
  return 1
}

type_in_field() {
  local desc="$1" text="$2" tries="${3:-4}"
  if ! tap_text "$desc" exact; then
    scroll_down
    if ! tap_text "$desc" exact; then
      tap_scroll "$desc" "$tries" || true
    fi
  fi
  sleep 1
  adb shell input text "$text" || true
  sleep 1
  adb shell input keyevent 66 || true
  sleep 1
}

solve_gate() {
  dump_ui gate
  local ans
  ans=$(python3 - "$OUT/gate.xml" <<'PY'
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
  echo "gate answer: [$ans]" | tee -a "$OUT/taps.txt"
  if [ -z "$ans" ]; then
    echo "gate question not found" | tee -a "$OUT/taps.txt"
    return 1
  fi
  tap_text "Gate answer field" exact || true
  sleep 1
  adb shell input text "$ans" || true
  sleep 1
  tap_text "UNLOCK" exact || true
  sleep 2
  return 0
}

# ---------- 1. welcome ----------
launch
sleep 5
shot 01-welcome 1
dump_ui 01-welcome
check "welcome title" "FOCUS LOCK" "$OUT/01-welcome.xml"
check "welcome tagline" "Pick the apps. Lock the time. Get your life back." "$OUT/01-welcome.xml"
check "welcome bullet strict" "Strict mode: a running lock cannot be stopped" "$OUT/01-welcome.xml"
check "welcome bullet gate" "Rules and settings sit behind a math gate" "$OUT/01-welcome.xml"
check "welcome honest limit" "cannot block its own uninstall" "$OUT/01-welcome.xml"
check "welcome get started" "GET STARTED" "$OUT/01-welcome.xml"
tap_text "GET STARTED" exact || true
sleep 2

# ---------- 2. permissions ----------
dump_ui 02-perms-off
check "perms title" "PERMISSIONS" "$OUT/02-perms-off.xml"
check "perms 0 of 4" "0/4 PERMISSIONS ON" "$OUT/02-perms-off.xml"
check "perms a11y row" "Accessibility service" "$OUT/02-perms-off.xml"
check "perms overlay row" "Draw over other apps" "$OUT/02-perms-off.xml"
check "perms usage row" "Usage access" "$OUT/02-perms-off.xml"
check "perms admin row" "Device admin" "$OUT/02-perms-off.xml"
check "perms continue button" "CONTINUE" "$OUT/02-perms-off.xml"

# grant all four the way the settings screens would
adb shell settings put secure enabled_accessibility_services "$PKG/$PKG.FocusAccessibility" > "$OUT/grant_a11y.txt" 2>&1 || true
adb shell settings put secure accessibility_enabled 1 > "$OUT/grant_a11y2.txt" 2>&1 || true
adb shell appops set "$PKG" SYSTEM_ALERT_WINDOW allow > "$OUT/grant_overlay.txt" 2>&1 || true
adb shell appops set "$PKG" GET_USAGE_STATS allow > "$OUT/grant_usage.txt" 2>&1 || true
adb shell cmd appops set "$PKG" android:get_usage_stats allow >> "$OUT/grant_usage.txt" 2>&1 || true
adb shell dpm set-active-admin "$PKG/$PKG.AdminReceiver" > "$OUT/grant_admin.txt" 2>&1 || true
sleep 4
dump_ui 03-perms-on
check "perms 4 of 4" "4/4 PERMISSIONS ON" "$OUT/03-perms-on.xml"
check "perms ready text" "Blocking works" "$OUT/03-perms-on.xml"
shot 03-perms-on 1
tap_text "CONTINUE" exact || true
sleep 2

# ---------- 3. onboarding app picker ----------
dump_ui 04-pick
check "pick title" "PICK YOUR DISTRACTIONS" "$OUT/04-pick.xml"
check "pick search" "Search apps field" "$OUT/04-pick.xml"
check "pick skip" "SKIP FOR NOW" "$OUT/04-pick.xml"
tap_text "Search apps field" exact || true
sleep 1
adb shell input text "Camera" || true
sleep 1
adb shell input keyevent 66 || true
sleep 2
dump_ui 04b-pick-camera
check "pick camera row" "Camera" "$OUT/04b-pick-camera.xml"
tap_text "Camera" exact || true
sleep 2
dump_ui 04c-pick-selected
check "pick lock button" "LOCK THESE APPS (1)" "$OUT/04c-pick-selected.xml"
tap_text "LOCK THESE APPS (1)" exact || true
sleep 3

# ---------- 4. home + demo block screen ----------
shot 05-home 1
dump_ui 05-home
check "home title" "FOCUS LOCK" "$OUT/05-home.xml"
check "home master on" "Focus Lock is ON" "$OUT/05-home.xml"
check_absent "home no locking off warning" "LOCKING IS OFF" "$OUT/05-home.xml"
check "home ring label" "MIN TODAY" "$OUT/05-home.xml"
check "home session button" "START SESSION" "$OUT/05-home.xml"
check "home duration 25" "25 MIN" "$OUT/05-home.xml"
check "home demo button" "TRY A BLOCK SCREEN" "$OUT/05-home.xml"
check "home tabs rules" "RULES" "$OUT/05-home.xml"
check "home tabs stats" "STATS" "$OUT/05-home.xml"
check "home tabs settings" "SETTINGS" "$OUT/05-home.xml"

tap_scroll "TRY A BLOCK SCREEN" 3 || true
sleep 3
shot 06-block 1
dump_ui 06-block
check "block title" "LOCKED BY STUDY" "$OUT/06-block.xml"
check "block app label" "Demo App" "$OUT/06-block.xml"
check "block preview pill" "PREVIEW" "$OUT/06-block.xml"
check "block strict reason" "strict mode: no cancel" "$OUT/06-block.xml"
check "block time left" "TIME LEFT" "$OUT/06-block.xml"
check "block quote card" "WHILE YOU WAIT" "$OUT/06-block.xml"
check "block another quote" "ANOTHER QUOTE" "$OUT/06-block.xml"
check "block game" "TAP TO JUMP" "$OUT/06-block.xml"
check "block close preview" "CLOSE PREVIEW" "$OUT/06-block.xml"
check_absent "block strict demo has no exit" "SOLVE TO LEAVE" "$OUT/06-block.xml"
tap_text "ANOTHER QUOTE" exact || true
sleep 1
tap_scroll "CLOSE PREVIEW" 3 || true
sleep 2
dump_ui 06b-home-back
check "back on home after preview" "Focus Lock is ON" "$OUT/06b-home-back.xml"

# ---------- 5. rules: seeded schedules, limit and group ----------
tap_text "RULES" exact || true
sleep 2
shot 07-rules 1
dump_ui 07-rules
check "rules title" "RULES & LIMITS" "$OUT/07-rules.xml"
check "rules study" "Study" "$OUT/07-rules.xml"
check "rules sleep" "Sleep" "$OUT/07-rules.xml"
check "rules school" "School" "$OUT/07-rules.xml"
check "rules study days" "Sun-Thu" "$OUT/07-rules.xml"
check "rules study time" "16:00 - 18:00" "$OUT/07-rules.xml"
check "rules study targets" "Targets: Distractions" "$OUT/07-rules.xml"
check "rules new schedule" "+ NEW SCHEDULE" "$OUT/07-rules.xml"

# gate: wrong answer first, then cancel
tap_text "+ NEW SCHEDULE" exact || true
sleep 2
dump_ui 08-gate
check "gate title" "MATH CHECK" "$OUT/08-gate.xml"
check "gate question" "÷" "$OUT/08-gate.xml"
check "gate answer field" "Gate answer field" "$OUT/08-gate.xml"
check "gate unlock" "UNLOCK" "$OUT/08-gate.xml"
tap_text "Gate answer field" exact || true
sleep 1
adb shell input text "1" || true
sleep 1
tap_text "UNLOCK" exact || true
sleep 2
dump_ui 08b-gate-wrong
check "gate rejects wrong answer" "Wrong answer" "$OUT/08b-gate-wrong.xml"
tap_text "← BACK" exact || true
sleep 2
dump_ui 08c-gate-cancelled
check "gate cancel back to rules" "RULES & LIMITS" "$OUT/08c-gate-cancelled.xml"

# ---------- 6. new schedule ----------
tap_text "+ NEW SCHEDULE" exact || true
sleep 2
solve_gate || true
sleep 2
dump_ui 09-sched-editor
check "sched editor title" "NEW SCHEDULE" "$OUT/09-sched-editor.xml"
check "sched name field" "Schedule name field" "$OUT/09-sched-editor.xml"
check "sched days chips" "SUN-THU" "$OUT/09-sched-editor.xml"
check "sched default start" "19:00" "$OUT/09-sched-editor.xml"
check "sched default end" "20:00" "$OUT/09-sched-editor.xml"
check "sched save button" "SAVE SCHEDULE" "$OUT/09-sched-editor.xml"
type_in_field "Schedule name field" "Gym" 3
tap_text "SUN-THU" exact || true
sleep 1
tap_text "START +" exact || true
sleep 1
tap_text "END +" exact || true
sleep 2
dump_ui 10-sched-filled
check "sched day chosen" "Sun-Thu" "$OUT/10-sched-filled.xml"
check "sched start plus 30" "19:30" "$OUT/10-sched-filled.xml"
check "sched end plus 30" "20:30" "$OUT/10-sched-filled.xml"
tap_scroll "PICK APPS & GROUPS" 4 || true
sleep 2
shot 11-picker 1
dump_ui 11-picker
check "picker title" "PICK APPS & GROUPS" "$OUT/11-picker.xml"
check "picker groups section" "GROUPS" "$OUT/11-picker.xml"
check "picker group chip" "Distractions" "$OUT/11-picker.xml"
check "picker apps section" "APPS" "$OUT/11-picker.xml"
tap_text "Distractions" exact || true
sleep 1
tap_text "Search apps field" exact || true
sleep 1
adb shell input text "Camera" || true
sleep 1
adb shell input keyevent 66 || true
sleep 2
dump_ui 12-picker-camera
check "picker camera row" "Camera" "$OUT/12-picker-camera.xml"
tap_text "Camera" exact || true
sleep 2
dump_ui 12b-picker-two
check "picker done count two" "DONE (2)" "$OUT/12b-picker-two.xml"
tap_text "DONE (2)" exact || true
sleep 2
dump_ui 13-sched-targets
check "sched targets listed" "Distractions, Camera" "$OUT/13-sched-targets.xml"
tap_scroll "SAVE SCHEDULE" 5 || true
sleep 2
dump_ui 14-rules-saved
check "sched gym saved" "Gym" "$OUT/14-rules-saved.xml"
check "sched gym time" "19:30 - 20:30" "$OUT/14-rules-saved.xml"

# ---------- 7. daily limit ----------
scroll_top
tap_scroll "+ NEW LIMIT" 6 || true
sleep 2
solve_gate || true
sleep 2
dump_ui 15-limit-editor
check "limit editor title" "NEW LIMIT" "$OUT/15-limit-editor.xml"
check "limit target picker" "PICK APP OR GROUP" "$OUT/15-limit-editor.xml"
check "limit daily heading" "DAILY LIMIT" "$OUT/15-limit-editor.xml"
check "limit save button" "SAVE LIMIT" "$OUT/15-limit-editor.xml"
tap_text "PICK APP OR GROUP" exact || true
sleep 2
dump_ui 16-limit-picker
check "limit picker title" "PICK APP OR GROUP" "$OUT/16-limit-picker.xml"
tap_text "Search apps field" exact || true
sleep 1
adb shell input text "Camera" || true
sleep 1
adb shell input keyevent 66 || true
sleep 2
tap_text "Camera" exact || true
sleep 2
dump_ui 17-limit-target
check "limit target camera" "Camera" "$OUT/17-limit-target.xml"
tap_text "30 MIN" exact || true
sleep 1
tap_text "SAVE LIMIT" exact || true
sleep 2
dump_ui 17b-rules-limit
check "limit saved row" "30 min a day" "$OUT/17b-rules-limit.xml"

# ---------- 8. group ----------
scroll_top
tap_scroll "+ NEW GROUP" 6 || true
sleep 2
solve_gate || true
sleep 2
dump_ui 18-group-editor
check "group editor title" "NEW GROUP" "$OUT/18-group-editor.xml"
check "group name field" "Group name field" "$OUT/18-group-editor.xml"
check "group pick apps" "PICK APPS" "$OUT/18-group-editor.xml"
check "group daily heading" "GROUP DAILY LIMIT" "$OUT/18-group-editor.xml"
check "group save button" "SAVE GROUP" "$OUT/18-group-editor.xml"
type_in_field "Group name field" "Social" 3
tap_text "GOLD" exact || true
sleep 1
tap_text "PICK APPS" exact || true
sleep 2
dump_ui 19-group-picker
check "group picker title" "PICK GROUP APPS" "$OUT/19-group-picker.xml"
tap_text "Search apps field" exact || true
sleep 1
adb shell input text "Clock" || true
sleep 1
adb shell input keyevent 66 || true
sleep 2
dump_ui 19b-group-picker-clock
check "group picker clock row" "Clock" "$OUT/19b-group-picker-clock.xml"
tap_text "Clock" exact || true
sleep 2
tap_text "DONE (1)" exact || true
sleep 2
dump_ui 20-group-members
check "group member listed" "Clock" "$OUT/20-group-members.xml"
tap_text "60 MIN" exact || true
sleep 1
tap_scroll "SAVE GROUP" 4 || true
sleep 2
dump_ui 20b-rules-group
check "group social saved" "Social" "$OUT/20b-rules-group.xml"
check "group limit saved" "60 min a day" "$OUT/20b-rules-group.xml"

# ---------- 9. stats ----------
tap_text "STATS" exact || true
sleep 2
shot 21-stats 1
dump_ui 21-stats
check "stats title" "PROGRESS" "$OUT/21-stats.xml"
check "stats ring" "MIN TODAY" "$OUT/21-stats.xml"
check "stats streak tile" "STREAK" "$OUT/21-stats.xml"
check "stats longest tile" "LONGEST" "$OUT/21-stats.xml"
check "stats blocked today tile" "BLOCKED TODAY" "$OUT/21-stats.xml"
check "stats total blocked tile" "TOTAL BLOCKED" "$OUT/21-stats.xml"
check "stats broken locks tile" "BROKEN LOCKS" "$OUT/21-stats.xml"
check "stats dino best tile" "DINO BEST" "$OUT/21-stats.xml"
scroll_down
sleep 1
dump_ui 21b-stats
scroll_down
sleep 1
dump_ui 21c-stats
scroll_down
sleep 1
dump_ui 21d-stats
check_any "stats week chart" "LAST 7 DAYS" "$OUT/21-stats.xml" "$OUT/21b-stats.xml" "$OUT/21c-stats.xml" "$OUT/21d-stats.xml"
check_any "stats most blocked" "MOST BLOCKED APPS" "$OUT/21-stats.xml" "$OUT/21b-stats.xml" "$OUT/21c-stats.xml" "$OUT/21d-stats.xml"
check_any "stats dino run" "DINO RUN" "$OUT/21-stats.xml" "$OUT/21b-stats.xml" "$OUT/21c-stats.xml" "$OUT/21d-stats.xml"
check_any "stats reset button" "RESET STATS" "$OUT/21-stats.xml" "$OUT/21b-stats.xml" "$OUT/21c-stats.xml" "$OUT/21d-stats.xml"

# ---------- 10. settings behind the gate ----------
tap_text "SETTINGS" exact || true
sleep 2
dump_ui 22-gate-settings
check "settings gated" "MATH CHECK" "$OUT/22-gate-settings.xml"
solve_gate || true
sleep 2
shot 23-settings 1
dump_ui 23-settings
check "settings title" "SETTINGS" "$OUT/23-settings.xml"
check "settings perms 4 of 4" "4/4 PERMISSIONS ON" "$OUT/23-settings.xml"
check "settings strict row" "Strict mode" "$OUT/23-settings.xml"
check "settings strict on" "STRICT IS ON" "$OUT/23-settings.xml"
check "settings emergency row" "Emergency & contacts" "$OUT/23-settings.xml"
check "settings vibrate row" "Vibrate on block" "$OUT/23-settings.xml"
scroll_down
sleep 1
dump_ui 23b-settings
scroll_down
sleep 1
dump_ui 23c-settings
check_any "settings honest limits" "HONEST LIMITS" "$OUT/23-settings.xml" "$OUT/23b-settings.xml" "$OUT/23c-settings.xml"
check_any "settings honest uninstall" "cannot block its own uninstall" "$OUT/23-settings.xml" "$OUT/23b-settings.xml" "$OUT/23c-settings.xml"
check_any "settings version" "FOCUS LOCK v1.0" "$OUT/23-settings.xml" "$OUT/23b-settings.xml" "$OUT/23c-settings.xml"
check_any "settings build sha" "Build " "$OUT/23-settings.xml" "$OUT/23b-settings.xml" "$OUT/23c-settings.xml"

# ---------- 11. focus session, strict cannot be stopped ----------
tap_text "HOME" exact || true
sleep 2
scroll_top
sleep 1
tap_scroll "25 MIN" 4 || true
sleep 1
tap_text "START SESSION" exact || true
sleep 3
shot 25-session 1
dump_ui 25-session
check "session running name" "FOCUS 25" "$OUT/25-session.xml"
check "session time left" "TIME LEFT" "$OUT/25-session.xml"
check "session strict pill" "STRICT MODE - CANNOT BE STOPPED" "$OUT/25-session.xml"
check_absent "session strict no end button" "END SESSION" "$OUT/25-session.xml"

tap_text "SETTINGS" exact || true
sleep 2
solve_gate || true
sleep 2
tap_text "Strict mode" exact || true
sleep 2
dump_ui 26-strict-off
check "strict turned off" "STRICT IS OFF" "$OUT/26-strict-off.xml"
tap_text "HOME" exact || true
sleep 2
dump_ui 27-home-session-end
check "non strict end button" "END SESSION" "$OUT/27-home-session-end.xml"
tap_text "END SESSION" exact || true
sleep 2
solve_gate || true
sleep 2
dump_ui 28-session-ended
check_absent "session ended" "FOCUS 25" "$OUT/28-session-ended.xml"
check "master still on after session" "Focus Lock is ON" "$OUT/28-session-ended.xml"

tap_text "SETTINGS" exact || true
sleep 2
solve_gate || true
sleep 2
tap_text "Strict mode" exact || true
sleep 2
dump_ui 29-strict-on
check "strict back on" "STRICT IS ON" "$OUT/29-strict-on.xml"
tap_text "HOME" exact || true
sleep 2

# ---------- 12. saved on disk, survives a restart ----------
adb shell run-as "$PKG" cat shared_prefs/focuslock.xml > "$OUT/prefs.xml" 2>/dev/null || true
if grep -qF "Gym" "$OUT/prefs.xml"; then echo "schedule saved on disk: YES" >> "$OUT/checks.txt"; else echo "schedule saved on disk: NO" >> "$OUT/checks.txt"; fi
if grep -qF "Social" "$OUT/prefs.xml"; then echo "group saved on disk: YES" >> "$OUT/checks.txt"; else echo "group saved on disk: NO" >> "$OUT/checks.txt"; fi
if grep -qF "Camera" "$OUT/prefs.xml"; then echo "limit target saved on disk: YES" >> "$OUT/checks.txt"; else echo "limit target saved on disk: NO" >> "$OUT/checks.txt"; fi
launch
sleep 5
shot 30-relaunch 1
dump_ui 30-relaunch
check "relaunch skips onboarding" "Focus Lock is ON" "$OUT/30-relaunch.xml"
check_absent "relaunch no welcome" "GET STARTED" "$OUT/30-relaunch.xml"
tap_text "RULES" exact || true
sleep 2
dump_ui 31-relaunch-rules
check "relaunch keeps gym" "Gym" "$OUT/31-relaunch-rules.xml"
tap_scroll "Social" 6 || true
sleep 1
dump_ui 31b-relaunch-groups
check "relaunch keeps social" "Social" "$OUT/31b-relaunch-groups.xml"

# ---------- 13. services declared and enabled ----------
adb shell dumpsys package "$PKG" > "$OUT/pkg.txt" 2>/dev/null || true
grep -i "FocusAccessibility" "$OUT/pkg.txt" > "$OUT/a11y_pkg.txt" || true
if [ -s "$OUT/a11y_pkg.txt" ]; then echo "accessibility service declared: YES" >> "$OUT/checks.txt"; else echo "accessibility service declared: NO" >> "$OUT/checks.txt"; fi
adb shell settings get secure enabled_accessibility_services > "$OUT/a11y_setting.txt" 2>/dev/null || true
if grep -q "com.ace.focuslock" "$OUT/a11y_setting.txt"; then echo "accessibility enabled in secure settings: YES" >> "$OUT/checks.txt"; else echo "accessibility enabled in secure settings: NO" >> "$OUT/checks.txt"; fi
adb shell dumpsys device_policy > "$OUT/policy.txt" 2>/dev/null || true
grep -i "com.ace.focuslock" "$OUT/policy.txt" > "$OUT/admin_on.txt" || true
if [ -s "$OUT/admin_on.txt" ]; then echo "device admin active: YES" >> "$OUT/checks.txt"; else echo "device admin active: NO" >> "$OUT/checks.txt"; fi

# ---------- logs ----------
adb logcat -d > "$OUT/logcat.txt" 2>/dev/null || true
grep -i "FATAL EXCEPTION" "$OUT/logcat.txt" > "$OUT/crash.txt" || true
PID=$(adb shell pidof "$PKG" | tr -d '\r' || true)
echo "pid: $PID" > "$OUT/pid.txt"
if [ -n "$PID" ]; then echo "app alive at end: YES" >> "$OUT/checks.txt"; else echo "app alive at end: NO" >> "$OUT/checks.txt"; fi
if [ -s "$OUT/crash.txt" ]; then echo "crash: YES" >> "$OUT/checks.txt"; else echo "crash: NO" >> "$OUT/checks.txt"; fi
echo "--- checks ---"
cat "$OUT/checks.txt" || true
echo "--- taps ---"
cat "$OUT/taps.txt" || true
if [ -s "$OUT/crash.txt" ]; then exit 1; fi
exit 0
