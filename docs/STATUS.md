# Status, 30 December 2026

Test version 0.1.0. The source code is public. There is no release.

## Tested
On virtual phones only. No real phone yet.

- Logic tests on the computer: dates, reminders, country rules, fuel maths and backup encryption.
- 17 tests on Android 16: backup and restore (replace, merge, wrong password, cut file, partial backup, lost files), photo encryption, a lost key, a damaged database, reminders, deleting and plain export. An earlier version also passed 11 of these on Android 7.
- By hand on Android 16: a reminder arrives by itself and comes back after a restart, notifications refused and allowed again, camera, app lock, four languages, 200% text on some screens.

## Not tested
- Real phones, above all Xiaomi, Oppo, Vivo and Samsung, which stop apps in the background.
- The home screen widget, a screen reader (TalkBack), a full phone, and automatic backup into a real cloud folder.

## Known limits
- Dates and names are not encrypted a second time. Photos and backups are.
- Google Drive may not offer a folder for automatic backup. Use "Save to cloud or phone".
- Old photos stay with a renewed paper. Each photo shows the day it was added.
- On a phone turned sideways, the sign covers the top of the vehicle on Home.

## Needs a person before a release
- Native speakers to check the Bangla, Hindi and Arabic texts.
- Tests on real phones.
- A search for the name in the official trademark registers.
- A last look at the app ID `io.github.iammhador.vehicledocsdue`, which can never change after the first release.
- A signing key, kept outside this repository.
