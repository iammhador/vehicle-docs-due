# Vehicle Docs Due

**Never pay a fine for an expired vehicle paper again.**

A free, open-source Android app that reminds you before your vehicle papers expire: road tax, insurance, fitness certificate, inspection, permit and driving licence. It works without internet and has no ads, no account and no tracking.

[![Checks](https://github.com/iammhador/vehicle-docs-due/actions/workflows/checks.yml/badge.svg)](https://github.com/iammhador/vehicle-docs-due/actions/workflows/checks.yml)
[![Licence: GPL-3.0-or-later](https://img.shields.io/badge/licence-GPL--3.0--or--later-blue)](LICENSE)
![Android 7 and newer](https://img.shields.io/badge/Android-7%20and%20newer-3DDC84)

<p>
  <img src="docs/screenshots/01-home-valid.png" width="19%" alt="Home, all papers valid">
  <img src="docs/screenshots/03-home-expired.png" width="19%" alt="Home, one paper expired">
  <img src="docs/screenshots/04-papers.png" width="19%" alt="All papers in one list">
  <img src="docs/screenshots/07-fuel.png" width="19%" alt="Fuel, with the distance and mileage of each fill-up">
  <img src="docs/screenshots/11-dark.png" width="19%" alt="Home in the dark theme">
</p>

> **Test version 0.1.0.** [Download the APK](https://github.com/iammhador/vehicle-docs-due/releases). It has been tested on virtual phones only, so do not make it your only reminder. See [what is tested and what is not](docs/STATUS.md).

## What it does

- **Reminds you** 30, 14, 7, 3 and 1 days before, on the day, and then every week until you renew. You can change the days and the time.
- **Checks itself.** One page checks the main phone settings that can stop reminders, and gives tips for some phone makers.
- **Keeps your papers together**, with photos and PDFs stored encrypted.
- **Suggests common papers** for your vehicle in 31 countries. Please check them against your own.
- **Tracks servicing and fuel**: by date, or by distance from the odometer readings you type in, with monthly cost, the distance since the last reading and mileage, in km or miles. Petrol, diesel, CNG, LPG and electric.
- **Keeps drivers too**, each with their own licence dates.
- **Backs up** into one file locked with your password, for your own cloud or a new phone. It can also do this by itself, to a folder you choose.
- **Works for one motorcycle or a small fleet.** All papers are in one list, the most urgent first, with search when there are many.
- **Shows the next paper on your home screen**, with a widget.
- **Locks**, if you like, with your phone's own PIN or fingerprint.
- **Speaks** English, Bangla, Hindi and Arabic.
- **Follows your phone** in light and dark theme.

It has 24 vehicle types: motorcycles, cars, CNGs and auto-rickshaws, buses, trucks, tractors and more.

## Countries

The app only *suggests* a next date. The date printed on your paper always comes first.

| How sure we are | Countries |
|---|---|
| Main rules read from official sources, with links | Australia, Bangladesh, Canada, France, Germany, India, Italy, Japan, Saudi Arabia, Singapore, South Africa, Spain, United Kingdom, United States, Vietnam |
| Some rules still need checking | Brazil, Indonesia, Malaysia, Mexico, Nepal, Nigeria, Philippines, Qatar, Sri Lanka, Thailand, Turkey, United Arab Emirates |
| Papers are listed, no dates suggested | Egypt, Kenya, Kuwait, Pakistan |

In most countries a date is suggested only for the inspection. You type the other dates.

Even in the first group, some rules come from second-hand sources or differ by state, as in the United States. The app says so beside each one. For Brazil, Mexico and Sri Lanka it does not suggest dates yet. Any other country works too: you type the dates yourself.

**Found a wrong rule?** [Tell us](https://github.com/iammhador/vehicle-docs-due/issues/new?template=country-rule.yml), or fix it yourself. Each country is one text file, and you do not need to write code. See [COUNTRY_FILES.md](docs/COUNTRY_FILES.md).

## Privacy and security

- The app has **no internet permission**, so it cannot send your data anywhere.
- Photos and PDFs are encrypted (AES-GCM), with a key protected by Android Keystore.
- Dates, names and plate numbers sit in the app's private storage, which Android protects. They are not encrypted a second time.
- Notifications hide paper names on the lock screen, if your phone is set to hide sensitive notifications.
- A backup is locked with your password. If you forget it, nobody can open the file, including us.
- You can also export everything as open files (CSV and photos). These are **not** encrypted.

To report a security problem, see [SECURITY.md](SECURITY.md).

## Build it

You need JDK 17 or newer and the Android SDK. Clone the project, then:

```
./gradlew :app:assembleDebug              # makes app/build/outputs/apk/debug/app-debug.apk
./gradlew :app:testDebugUnitTest          # dates, rules and fuel maths
./gradlew :app:connectedDebugAndroidTest  # backup, encryption and reminders, on a phone or emulator
```

It is written in Kotlin with Jetpack Compose, Room and WorkManager.

| Folder | What it holds |
|---|---|
| `app/src/main/assets/countries` | Paper rules, one file per country |
| `.../domain` | Dates, reminders, rules and fuel maths, with no Android code |
| `.../data` | Database, settings and encrypted files |
| `.../reminders` | The alarm, the daily check and notifications |
| `.../backup` | The locked backup file |
| `.../ui` | Screens and drawings |

## Help out

The most useful help right now:

1. **Test on a real phone**, above all Xiaomi, Oppo, Vivo and Samsung.
2. **Check a translation** in Bangla, Hindi or Arabic, if it is your own language.
3. **Check your country's rules** against an official page.

[CONTRIBUTING.md](CONTRIBUTING.md) explains how.

## How AI was used

Claude, an AI model made by Anthropic, wrote the code, drawings, first translations and country research, directed by the project owner. Native speakers have not checked the translations yet.

## Licence

[GPL-3.0-or-later](LICENSE). You may use, study, share and change this app. If you share a changed version, share its source code under the same licence. The fonts are under the SIL Open Font License, see [docs/licences](docs/licences).

This is not a government app and does not look up government records. A photo of a paper may not be accepted in place of the real paper.
