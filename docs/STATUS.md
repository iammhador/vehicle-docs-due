# Status, 30 December 2026

Test version 0.1.0. The source code is public, and the APK is on [the releases page](https://github.com/iammhador/vehicle-docs-due/releases) as a test version. It is in no store.

## Tested
On virtual phones only. No real phone yet.

- Logic tests on the computer: dates, reminders, country rules, fuel maths and backup encryption.
- 36 tests on Android 7, 10, 13 and 16: backup and restore (replace, merge, wrong password, cut file, partial backup, lost files), photo encryption, a lost key, a damaged database, reminders, corrected fuel entries, deleting and plain export.
- Eight screen sizes, from a very small phone (480 × 800) to a tablet, an open foldable, half a split screen and a phone on its side.
- About 10,000 random taps on the four Android versions, without a crash.
- The app closed by Android in the middle of a form: the form comes back with what was typed.
- Another time zone, midnight and a corrected clock: the reminder stays at the right local time.
- By hand on Android 16: a reminder arrives by itself and comes back after a restart, notifications refused and allowed again, camera, app lock. After the new design, the main screens were looked at again in light and dark, in four languages, at 200% text, on a small phone, at tablet size and sideways. The main screens were also looked at on Android 7.
- The home screen widget: it shows the most urgent paper with its date, and a tap opens it. Also with no dates, with finished papers and with large text.
- An automatic backup whose folder was deleted: after four tries, about 11 minutes, the app shows a warning.
- The app left open over midnight: the days change by themselves.
- A long list (19 vehicles or more, 110 papers): the Papers page opens and scrolls smoothly.
- A notification left in the list: its words are updated without a sound, and it goes away once the paper is renewed.
- A reminder tapped while a form is half filled in: the reminder opens, and Back returns to the form.
- The phone turned while the password is typed, or while the file picker is open: the backup is still saved.
- A reminder after a restart, without opening the app.
- A country that is not in the list: "Another country", with the currency of the SIM's country.
- 300 fuel entries: the Fuel page opens and scrolls smoothly.
- The same paper renewed while its form is still open below: the form takes the new date and keeps what was typed.
- The widget on Android 7 with large text, and a tap on it.
- Three notes on Home at once, in all four languages, and their order for a screen reader.
- Rule notes in Hindi (India) and Arabic (Egypt, Kuwait, Qatar, Saudi Arabia, United Arab Emirates). A test checks that a translation keeps the same numbers. A native speaker has not checked the words yet.
- Battery use set to "Restricted": Home and the check page say that reminders may not arrive.
- A reminder tapped while the file picker is open: the same app comes to the front, and Back returns to the page before.
- The small release build (2.9 MB, first signed with a test key): first setup, backup, wipe and restore. A newer build installed over an older one keeps the data and the photos.
- Very long names on Home, Papers, Servicing and the page of a paper.
- The 129 libraries of the release build against the public OSV list of security problems: none known (30 December 2026).
- Damaged data: a new backup is refused, the older file stays, and a restore brings everything back. A form that was open before the restore is closed.
- An update from the first database version to the second, with data, and an older backup restored in the new version.
- Servicing by distance on a vehicle without an odometer reading; a fill-up deleted; a reading corrected.
- A phone with no free space: a photo is refused with a clear message, and the app goes on working.
- A backup saved with the file picker and restored after the app was wiped, also with a wrong password first.
- Automatic backup into a folder on the phone: the first copy, and a second one by itself some minutes after a change.

## Not tested
- Real phones, above all Xiaomi, Oppo, Vivo and Samsung, which stop apps in the background.
- A screen reader (TalkBack) in real use. Only the names of the buttons were checked.
- Automatic backup into a real cloud folder.

## Known limits
- Dates and names are not encrypted a second time. Photos and backups are.
- Google Drive may not offer a folder for automatic backup. Use "Save to cloud or phone".
- Money is kept with two decimals, so the third one is rounded in Kuwait.
- With two kinds of fuel (petrol and gas), mileage counts only the distance between two full tanks of the same fuel. For a car that uses both in turn it is a rough value or missing. Litres per 100 km is not offered.
- When a fill-up in the middle is deleted, mileage looks too good, unless the next one is typed again with "I missed a fill-up".
- An entry in the phone's calendar does not change when the paper is renewed.
- Old photos stay with a renewed paper. Each photo shows the day it was added.

## Needs a person before a store
- Native speakers to check the Bangla, Hindi and Arabic texts.
- Tests on real phones.
- A search for the name in the official trademark registers.
- Registration as a developer with Google. Since 30 September 2026, Android phones in Brazil, Indonesia, Singapore and Thailand need it for a normal installation, and Google plans the same for all countries in 2027 ([Google's guide](https://developer.android.com/developer-verification/guides)).
- A safe second copy of the signing key, which is kept outside this repository. Without it no update is possible.

See also [the page for test persons](TESTERS.md).
