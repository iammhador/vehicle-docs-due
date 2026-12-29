# Help with Vehicle Docs Due

Thank you. You do not need to be a programmer for most of this.

## Correct a country rule

1. Open the country's file in `app/src/main/assets/countries`. [COUNTRY_FILES.md](docs/COUNTRY_FILES.md) explains every field.
2. Change the rule, add a link to an **official** page, and update the `checked` date.
3. Send a pull request, or open an issue with the link and we will make the change.

Never write a rule from memory. If only a newspaper confirms it, leave the date out and say so in the note. A missing date is safer than a wrong one.

## Correct a translation

The texts are in `app/src/main/res/values-bn`, `values-hi` and `values-ar`, in `strings.xml`. Keep marks such as `%1$s` and `%d`. Use short, everyday words.

## Report a problem

Say which phone and Android version you have, what you did, and what happened. **Hide plate numbers, names and document numbers in screenshots.**

## Change the code

```
./gradlew :app:testDebugUnitTest :app:lintDebug
```

- Both must pass. If you touch backup, encryption or reminders, also run `./gradlew :app:connectedDebugAndroidTest`.
- Do not add the internet permission, tracking, ads or libraries that are not free software.
- A new text needs all four languages.
- A database change needs a migration, and old backups must still open. See the note above `AppDatabase` in `Db.kt`.

By contributing, you agree that your work is shared under GPL-3.0-or-later.
