# Focus Lock

Block any app you pick, on schedules you set or daily limits you set. Strict mode means a running lock cannot be stopped. Emergencies stay open: the dialer, emergency calls and contacts.

Personal app, sideloaded onto Ace's phone. Never Google Play.

## Honest limits on an unrooted Android phone

- Focus Lock cannot block its own uninstall from the system Settings app. Device Admin is used so uninstalling needs the admin turned off first.
- Focus Lock does not block the system Settings app itself. If Settings is opened during a strict lock it is recorded as a broken lock on the streak.
- Enforcement needs the Accessibility service, draw-over-other-apps and usage access. Without them the app shows what is off.

## Build

Every push to `main` runs `.github/workflows/build.yml` and publishes `focuslock-arm64-<sha>.apk` on the release `latest`. `gauntlet.yml` runs the app on an emulator, drives it with `scripts/gauntlet.sh` and uploads screenshots and `checks.txt`.
