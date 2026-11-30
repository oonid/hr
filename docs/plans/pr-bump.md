# Bump pr in hr: Implementation Plan

> Execute this plan task by task, with a review after each. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** hr runs on pr's current `main` (oonid/pr `9c67877`, PRs #63–#73), with its tests passing, its CI building against the pinned NDK, and the gateway, chat and terminal working on the phone, with no command text or output in logcat.

**Architecture:** move the `vendor/pr` submodule from `7029b1f` to `9c67877`, then adapt hr where pr's library contracts changed (`:session-core`, `:proot-engine`, the bundled `pr-cli`). hr's own code stays as it is unless a change is needed to compile, to keep a test meaningful, or to keep a secret out of logs. Before the bump, one pr-only check on the phone: a multi-layer image installs correctly with the current pr-cli (layer type changes and hard links had host tests only).

**Tech Stack:** Kotlin, Gradle (AGP 9.4.1, Gradle 9.8.2), JUnit JVM tests (`:app:testDebugUnitTest`), NDK 27.2.12479018 (now pinned by pr's native modules); one APK for the phone.

**Spec:** pr's merged PRs #63–#73 (their descriptions name what changed for library consumers); pr `docs/design/session-core.md` and `docs/design/proot-engine-library.md` at `9c67877`.

## What changed in pr for hr (7029b1f..9c67877)

- **`:session-core`:**
  - cancel sends SIGQUIT to proot before any SIGKILL and finds tracees by TracerPid;
  - a reaped command is never signalled;
  - End sweeps proot's session when proot is gone, so `ManagedSession.END_TIMEOUT_MS` is now 21 s (hr waits on it in `TerminalActivity.kt:115`);
  - `Pty` has a new member, `killSurvivors()`, with a default body;
  - `PrBootstrap.run()` returns `Boolean` (hr ignores it, `HrApp.kt:196`);
  - `PrCliCommand` logs only `pr-cli <subcommand>: <n> arguments` and no output lines;
  - the test fixture `FakePty.close()` now unblocks `read` (hr's `GatewayControllerTest` uses `FakePty`).
- **`:proot-engine`:**
  - `Session.close()` wakes a blocked read or write, and the terminal master is opened non-blocking;
  - `ProotLauncher` logs only summaries;
  - `startSession(isolated = true)` passes `--isolated`;
  - the native modules pin `ndkVersion = "27.2.12479018"`.
- **Bundled `pr-cli` and `proot`:**
  - each container has its own `/tmp` (hr uses no `/tmp` itself);
  - the Test binary is linked for 16 KiB pages;
  - proot is built with real 64-byte TLS;
  - backup, rename, copy and the registry are fixed, and logins log no command text.
  - The `PROOT_*` keys a container's `/etc/environment` sets are dropped (#66).

## Global Constraints

- hr's AGENTS.md: no comments; commits `fix|test|docs|chore: …`, subject and body ≤ 72 columns, no trailers, no AI/model/agent mention; no device identifiers; keys and secrets never in logs or the UI.
- Red first for any behaviour change in hr's own code; a pure bump with adaptation is checked by the existing tests plus the phone.
- Builds: `./gradlew :app:testDebugUnitTest` freely; `assembleDebug` and every phone step only after asking. pr's own containers on the phone (`alpine`, `ubtest`, `hermes` in the pr app) are not touched except by Task 1's scratch container.

## Review Focus

1. hr's gateway start, stop and restart still behave the same (End, cancel and the session states), now with the new End sweep and the 21 s bound.
2. hr's chat and terminal still work through the new `Session.close()` and the non-blocking master.
3. Nothing hr starts writes a command, its arguments, its output or a key to logcat (pr's summaries only).
4. hr's CI still builds: the pinned NDK is available on the runner.
5. hr's gateway container keeps working with a per-container `/tmp` and without `PROOT_*` from `/etc/environment`.

---

### Task 1: A multi-layer image on the phone (pr only)

**Where:** the pr app on the phone, through `adb shell run-as id.or.oo.pr files/usr/bin/pr-cli`; a scratch alias removed at the end.

- [ ] **Step 1:** On the host, pick an image with several layers that changes types or hard-links across layers. Check its layer count with the registry before downloading: anonymous token, then manifest. A good candidate is a Debian or Ubuntu based `docker.io/library/python:3.13-slim` (about 4 layers, about 45 MB). Record the image and its layer count.
- [ ] **Step 2:** (Ask first.) Install it as `rmlayers`:
  - `login rmlayers -- python3 -c 'print(1)'` works;
  - `login rmlayers -- dpkg -l | wc -l` lists packages;
  - one hard-linked file in the image reads correctly, for example `ls -li` on a known hard-linked pair, or `find / -xdev -links +1 -type f | head`;
  - run Test on `rmlayers` if it is cheap;
  - `remove rmlayers`.
- [ ] **Step 3:** Record the results in pr's `AGENTS.md` results line in a later pr docs commit (not in hr).

---

### Task 2: Bump `vendor/pr` and adapt hr

**Files:** `vendor/pr` (gitlink), `.github/workflows/*.yml`, hr sources and tests only where the bump requires it, AGENTS.md and README.md where they name pr's commit or behaviour.

- [ ] **Step 1:** `git -C vendor/pr fetch origin && git -C vendor/pr checkout 9c67877`, and `git -C vendor/pr submodule update --init vendor/termlib` (pr's termlib pin may have moved). Run `./gradlew :app:testDebugUnitTest`.
- [ ] **Step 2:** Fix every compile error and test failure. For each change in hr's code, say which pr change caused it. Expected:
  - `GatewayControllerTest`, because of `FakePty`'s new `close()` and `killSurvivors()` through `Pty by fake`, and End's sweep path;
  - anything that pinned `END_TIMEOUT_MS = 20_000`.
- [ ] **Step 3:** `HrApp.kt:196`: when `PrBootstrap.run()` returns false, log it once with `Log.w`, as pr's App does. No UI change.
- [ ] **Step 4:** Check hr's own `Log.*` calls for commands, arguments, output or keys. The secrets rule needs this; a first look found none. Fix any you find, red first.
- [ ] **Step 5:** CI: add a step that installs `ndk;27.2.12479018` with `sdkmanager` before Gradle (as pr's CI does), so the pinned `ndkVersion` resolves on the runner.
- [ ] **Step 6:** Docs: AGENTS.md and README.md wherever they name pr's commit or the behaviour that changed (the End timeout, logging).
- [ ] **Step 7:** Commits:
  - `chore: bump pr to 9c67877` (gitlink and CI step);
  - `fix: …` for each hr code change;
  - `docs: …`.

---

### Task 3: APK and the phone

- [ ] **Step 1:** (Ask first.) `./gradlew assembleDebug`; install hr.
- [ ] **Step 2:** (Ask first.) Phone, through hr's UI. Check the foreground app and the keyboard before every input. Keys never appear on screen or in a log:
  - the gateway starts and reaches its ready state, and a chat message gets a reply;
  - stop the gateway and start it again;
  - open the terminal, run `echo hi`, then `exit`; the session ends cleanly;
  - `adb logcat -d -s PR` shows only `pr-cli <subcommand>: <n> arguments` summaries and `login <container>: proot with <n> arguments`; no line holds a command, its output or a key;
  - `/tmp` inside hr's container is its own: `ls /tmp` from hr's terminal does not show pr's cache files;
  - nothing in the pr app changed.
- [ ] **Step 3:** Push and open the PR on oonid/hr, then stop for the merge.

## Not in this PR

- rs's bump and rs's own argument logging (`TerminalActivity.kt:202`): the rs PR.
- Adopting `startSession(isolated = true)` or any new pr feature in hr.
