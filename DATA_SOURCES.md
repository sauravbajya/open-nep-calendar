# Data sources

All data was collected and cross-checked on 2026-12-26 (BS 2083-09-11).
Nothing in the built-in data is computed by formula or guessed. Where sources
disagree, the decision and the reason are recorded below.

## 1. BS month lengths (BS 2000–2090)

Canonical file: `data/bs-month-days.csv` → `tools/gen_table.py` →
`app/src/main/kotlin/np/bajra/patro/cal/BuiltInCalendar.kt`.

| # | Source | Range | Notes |
|---|--------|-------|-------|
| A | medic/bikram-sambat, `test-data/daysInMonth.json` (github.com/medic/bikram-sambat) | 1970–2090 | Medic Mobile, used in health deployments in Nepal |
| B | Hamro Patro month pages, `hamropatro.com/en/calendar/{year}/{month}` (embedded calendar data: month lengths + AD date of every day) | 2000–2090 | 1092 month start dates, internally consistent |
| C | opensource-nepal/py-nepali, `nepali/date_converter.py` | 2000–2099 | |
| D | Dxillar/nepali-datetime, `nepali_datetime/data/calendar_bs.csv` | 1975–2100 | |
| E | Nepal Rajpatra, Part 5, Vol 75 No 67 (2082-11-18), MoHA 2083 holiday notice | 2083 | Lists every Saturday of 2083 and weekdays of holidays, which fixes every 2083 month length |

**Result:** A and B agree on every month of 2000–2090. The table uses them.

**Conflicts**

| Year | Disagreement | Decision |
|------|--------------|----------|
| 2062 | D has Baisakh 31 / Jestha 31; A, B, C have 30 / 32 | A/B/C. Hamro Patro shows Jestha 1, 2062 = 2005-05-14 |
| 2084–2090 | C diverges completely after 2083 (its rows repeat 2000-era patterns, i.e. extrapolated) | Ignore C beyond 2083 |
| 2087 | D has Mangsir 29 / Poush 30; A, B have 30 / 29 | A/B, but the year is provisional anyway |

**Official status:** 2083 is official (Rajpatra). 2084 is **not yet approved**: the
Nepal Panchanga Nirnayak Bikas Samiti had not announced the 2084 calendar and the
2084 holiday notice was not published as of early December 2026. Hamro Patro and
Khatain both show 2084 starting 2027-04-14 with the same month lengths as A/B.
**2084–2090 are marked provisional** and shown as such in the app. Years
2000–2083 are marked verified: past years where independent sources agree.

Range: the app covers BS 2000–2090. Sources go to 2099/2100 but those years are
projections with no agreement (C and D disagree), so they are not included.

## 2. Holidays and festivals, BS 2083

File: `data/assets/years/2083.json`.

Primary: **Nepal Rajpatra, Part 5, Vol 75 No 67, 2082-11-18**, "MoHA notice on public, festival
and substitute holidays for 2083", from moha.gov.np/page/government-and-public-holidays-in-2083
(scanned PDF, read page by page).

Supplementary official notices:
- MoHA notice 2083-05-09: Mohammed Jayanti on Bhadra 10 (Muslims only).
- Bakar Eid on Jestha 14 (2026-05-28): MoHA spokesperson announcement, reported by
  sharesansar.com, myrepublica, Himalayan Times, Annapurna Express.
- Gen-Z Shahid Diwas on Bhadra 23 (2026-09-08) declared a nationwide public holiday by
  Cabinet decision (onlinekhabar, myrepublica, sharesansar, spotlightnepal). The Rajpatra had
  listed it as a working day; the later decision wins.

Cross-check: Hamro Patro 2083 holidays, Khatain, embassy holiday list (Tel Aviv).

**Conflicts**

| Item | Rajpatra | Other | Decision |
|------|----------|-------|----------|
| Gyalpo Lhosar | Falgun 25 | Hamro Patro calendar day data puts it on Magh 24 with Sonam Lhosar. Hamro's own holiday list, examsanjal and the embassy list say Falgun 25 | Falgun 25 |
| Chhath, Kartik 30 | not a holiday | Hamro marks it as a holiday | Not a holiday |
| Gen-Z Shahid Diwas | office open | Cabinet declared a holiday | Holiday |
| Bhoto Jatra | "on the day" (valley) | Hamro: Asar 6. No official notice found | **Left out** (single source) |
| Eid ul-Fitr 2083 | "on the day" | not announced yet (≈ March 2027) | **Left out**, to be added when announced |
| Sirua Pawani, Matsyendranath Bhoto | "on the day" | no date | Left out |
| Guru Nanak Jayanti | "on the day" (Sikhs) | Hamro Mangsir 8; timeanddate and officeholidays give 2026-11-24 (= Mangsir 8) | Mangsir 8, not a general holiday |

Holiday flag: `holiday: true` only for holidays for everyone nationwide (Rajpatra 2.1, 6.1,
7.1, plus the two later decisions). Holidays for a group or region (women, a community, the
Kathmandu Valley, Terai) are `holiday: false` with a `noteNe`/`noteEn`. Fagu Purnima on Chaitra 7 is
marked a holiday because it applies to 56 of 77 districts including Kathmandu. Chaitra 8
(Terai) is not.

**2084:** the holiday list is not published (usually Falgun/Chaitra). No 2084 events are
included. Add them with a data file when published (see README).

## 3. Tithi

Calculated offline (`Tithi.kt`): Moon–Sun elongation at apparent sunrise in Kathmandu
(27.7172 N, 85.3240 E, UTC+05:45). Moon: Meeus ch. 47; Sun: Meeus ch. 25; ΔT:
Espenak–Meeus. The app labels it "calculated". An imported `tithi` value overrides it.

Comparison (unit tests, `app/src/test/resources`). The Hamro Patro file is their data in bulk, so
it is not in this repo and its tests are skipped when it is missing:

| Reference | Days | Mismatches |
|-----------|------|------------|
| Drik Panchang, Kathmandu, day pages (66 sampled 2083 days + 5 edge cases) | 71 | 2 (both 2024; boundary < 1 min from sunrise) |
| Hamro Patro panchanga index, BS 2079–2083 | 1826 | 5 (all ≤ 3 min from sunrise) |
| Official 2083 festival dates with a fixed tithi (10 festivals) | 10 | 0 |

The 5 Hamro mismatches: 2022-06-05, 2023-10-05, 2025-06-07 (Drik agrees with
the calculation), 2024-07-05, 2024-07-08 (Drik agrees with Hamro). They are
cases where the tithi changes within minutes of sunrise; the two panchangs
disagree with each other on these too.

**Hamro Patro's displayed tithi name** (`tithiShort`) disagrees with Hamro's own
panchanga index on 176 of 1826 days. On all 34 such 2083 days checked, Drik
Panchang agreed with the panchanga index and the calculation, not the displayed
name. Hamro's displayed tithi should not be used as a reference.
