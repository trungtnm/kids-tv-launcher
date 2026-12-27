# Instructions for agents

- **Pull requests:** agents merge their own pull requests in this repository, with a merge commit, once the tests pass (`./gradlew testDebugUnitTest`; there is no CI here). Decided by the owner on 2026-12-27.
- **Installing on the TV:** build on the Mac Mini, which holds the signing key, and run adb from there, with `adb nodaemon server` started in the SSH session itself; have someone turn on parent mode on the TV so the debugging approval prompt can be seen; update with `adb install -r` and never uninstall the app. See [Updating on a box](DEVELOPMENT.md#updating-on-a-box).
