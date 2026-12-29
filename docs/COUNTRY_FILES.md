# Country files

One JSON file per country: `app/src/main/assets/countries/<ISO code>.json`.
Anyone can correct a rule. No code change is needed.

The app only **suggests** a next date. The date printed on the paper always wins.

```json
{
  "code": "BD",
  "names": { "en": "Bangladesh", "bn": "বাংলাদেশ" },
  "currency": "BDT",
  "distance": "km",
  "volume": "l",
  "checked": "2026-12-29",
  "status": "ready",
  "regions": ["NSW"],
  "papers": [
    {
      "id": "fitness",
      "names": { "en": "Fitness certificate", "bn": "ফিটনেস সনদ" },
      "owner": "vehicle",
      "rules": [
        {
          "when": { "vehicles": ["car"], "uses": ["private"], "fuels": ["diesel"], "regions": ["NSW"], "registeredFrom": "2026-02-15" },
          "optional": false,
          "clock": "manufacture",
          "firstMonths": 60,
          "later": [ { "untilAgeYears": 8, "months": 24 }, { "months": 12 } ],
          "endOfMonth": false,
          "maxRenewals": 4,
          "status": "in_force",
          "grade": "A",
          "gradeLater": "B",
          "source": "https://...",
          "note": { "en": "Short plain sentence." }
        }
      ]
    }
  ]
}
```

| Field | Meaning |
|---|---|
| `status` (country) | `ready`, `confirm` or `none` (`none`: papers are listed, no dates are suggested) |
| `distance` / `volume` | `km` or `mi` / `l`, `gal_us` or `gal_uk` |
| `id` | Lower case, unique inside the file |
| `owner` | `vehicle` or `driver` |
| `rules` | The **first** rule whose `when` matches is used. If none matches, the paper is not suggested for that vehicle |
| `when` | Leave a key out to match everything |
| `optional` | `true`: offered and marked "Optional". When overdue, it never turns the vehicle red |
| `clock` | What the first period is counted from: `registration` or `manufacture`. With `manufacture` no first date is suggested, because only the year is known |
| `firstMonths` | First period in months. Leave out when unknown |
| `later` | Periods after that, by vehicle age on the renewal date. `untilAgeYears: 8` means until the vehicle turns 8, so on a birthday the shorter, safer period is used. The last item has no `untilAgeYears` |
| `endOfMonth` | `true`: due on the last day of the month |
| `maxRenewals` | The paper is finished after this many renewals. Needs `firstMonths`, exactly one `later` item, and the registration date of the vehicle |
| `when.registeredFrom`, `when.registeredBefore` | The rule is only for vehicles registered from, or before, this date |
| `status` (rule) | `in_force`, `suspended` or `optional` |
| `grade` / `gradeLater` | A official source read, B secondary source, C weak. `gradeLater` only when it differs |

Vehicle keys: `motorcycle scooter moped ebike cng autorickshaw erickshaw cargo3w car suv taxi microbus van pickup ambulance bus schoolbus truck tanker trailer motorhome tractor construction other`

Use keys: `private commercial rental public`

Fuel keys: `petrol diesel cng lpg electric hybrid`
