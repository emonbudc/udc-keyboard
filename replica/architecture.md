# Architecture — Ridmik Keyboard replica (clean-room, Full parity L)

> replica-architect ধাপ। ভিত্তি: `recon.md` + `features.csv` (17 screen inferred, 26 feature, 9 flow, 6 entity)।
> Owner সিদ্ধান্ত 2026-12-26: **Full parity (L)** — core slice নয়।
> নিজের original code/design। ব্যতিক্রম (owner সিদ্ধান্ত 2026-12-26): phonetic engine হিসেবে open-source **Ridmik Parser** (BSD-3-Clause, Copyright (c) 2012 Shamim Hasnath, `third_party/ridmik-parser/`, commit `2578618`) licence মেনে ব্যবহার হবে। Ridmik Android app proprietary — তার নাম, logo, theme asset, dictionary/prediction data নেওয়া হবে না।

- **প্রকল্প:** **UDC Keyboard** (নাম owner সিদ্ধান্ত 2026-12-26) — বাংলা keyboard IME; public repo `emonbudc/udc-keyboard`; package নাম প্রস্তাবিত `xyz.repdoc.udckeyboard` (owner অনুমোদন বাকি)
- **কার জন্য:** অযাচাইকৃত / owner সিদ্ধান্ত বাকি (নিজের ব্যবহার / niche / সবার জন্য product) — architecture-এ ধরা হয়েছে offline-first, account ছাড়া; product হলে পরে যোগ হবে
- **তারিখ:** 2026-12-26
- **আকার:** L (full parity; dictionary-র মান ধীরে ধীরে বাড়বে, এক release-এ ওদের সমান হবে না — এটা সৎ সীমা)

## Build পরিবেশ — GitHub Actions, public repo (owner সিদ্ধান্ত 2026-12-26)

- **Compile local-এ নয়, শুধু GitHub Actions-এ** — public repo-তে (owner নির্দেশ)। Workflow প্রস্তুত: `.github/workflows/build.yml` (push to `main` + manual dispatch → JDK 17 → `./gradlew assembleDebug` → APK artifact upload)।
- Public repo মানেই code সবার জন্য উন্মুক্ত — তাই কোনো secret/keystore কখনো repo-তে নয়; release signing হবে GitHub Secrets দিয়ে, owner অনুমোদনের পর।
- Repo: **`emonbudc/udc-keyboard`** (public, owner নাম দিয়েছেন 2026-12-26)। "Ridmik" নাম repo/app-এ ব্যবহার হবে না (অন্যের brand)।
- Local মেশিনে Android SDK আছে (platform `android-34` যাচাইকৃত), কিন্তু owner নির্দেশ অনুযায়ী compile-এর জন্য ব্যবহার হবে না — শুধু code লেখা/পরীক্ষা-নিরীক্ষার সহায়ক হিসেবে থাকতে পারে।
- Device-এ install/test owner-এর ফোনে হবে, Actions artifact থেকে APK নামিয়ে (IME emulator-এ পুরোপুরি যাচাই হয় না)।

## Stack সিদ্ধান্ত

| স্তর | পছন্দ | কারণ | বাতিল বিকল্প + কারণ |
|---|---|---|---|
| Platform | Android native, `InputMethodService` | Keyboard মানেই system IME; অন্য কোনো পথে সব app-এ কাজ করবে না | WebView/PWA — IME হতে পারে না; Flutter/React Native — IME অংশ native-ই লিখতে হয়, মাঝখানে স্তর বাড়ে, লাভ নেই |
| ভাষা | Kotlin | Android-এর standard, আগের প্রকল্পের toolchain-এর সঙ্গে মেলে | Java — চলবে, কিন্তু নতুন code-এ Kotlin-ই রক্ষণাবেক্ষণ সহজ |
| Keyboard surface UI | Custom `View` (নিজে আঁকা key grid) | IME window-তে touch, key-repeat, long-press, swipe gesture-এর উপর পূর্ণ নিয়ন্ত্রণ; হালকা ও দ্রুত | Jetpack Compose IME-তে — সম্ভব, কিন্তু IME lifecycle (LifecycleOwner/SavedState) জটিল, ঝুঁকি বেশি; settings app-এ Compose চলতে পারে |
| Settings/container app | Kotlin + Views বা Compose (design ধাপে ঠিক হবে) | সাধারণ app screen, IME-র সীমাবদ্ধতা নেই | — |
| Local database | Room (SQLite) | Dictionary, user word, clipboard, theme — structured query ও index দরকার | Plain file/JSON — suggestion query-তে ধীর ও ভঙ্গুর হবে |
| Settings storage | DataStore (Preferences) | Toggle/slider-এর জন্য হালকা, type-safe | SharedPreferences — পুরনো, async নয় |
| Backend | **নেই (v1)** — সম্পূর্ণ offline | Typing data ফোনের বাইরে না যাওয়াই keyboard-এর সবচেয়ে বড় trust; recon-এ privacy বিরোধ দেখা গেছে, নিজের দাবি যাচাইযোগ্য রাখতে offline-ই সেরা | Cloud sync/account — খরচ, privacy ঝুঁকি, Play data-safety জটিলতা; দরকার হলে পরে আলাদা সিদ্ধান্ত |
| Auth | নেই | Account ছাড়া keyboard চলে | Login — অপ্রয়োজনীয় বাধা |
| Payment | v1-এ নেই | আগে parity; monetization owner সিদ্ধান্ত (entrepreneur ধাপ) | আগেভাগে IAP/ads — scope বাড়ায়, trust কমায় |
| Voice | Android `SpeechRecognizer` (system service) | নিজে recognition বানানো অসম্ভব/অপ্রয়োজনীয়; system service-ই পথ | নিজের cloud ASR — খরচ + privacy |
| Emoji | System emoji font + নিজের panel/category সাজানো | Artwork অন্যের asset নয়, system-এরটাই সবার | নিজের emoji set আঁকা — বিশাল কাজ, লাভ কম |
| Build/Deploy | GitHub Actions (public repo) → APK artifact owner-কে; Play Store পরে owner সিদ্ধান্তে | Owner নির্দেশ 2026-12-26: local compile নয় | Local compile — owner বাতিল করেছেন; আগেভাগে Play — IME permission review-তে সময় লাগে |

## Module গঠন (একটাই Android app, ভেতরে ভাগ)

```
app/
  ime/          InputMethodService, keyboard window, composing region handling
  keyboard/     Key grid View, touch/gesture (swipe, hold-drag cursor, long-press)
  layouts/      Phonetic, English, Jatiyo, Probhat, symbol, number pad,
                Arabic, Chakma — প্রতিটা layout = data (keymap), code নয়
  phonetic/     Roman→বাংলা transliteration — ভিত্তি Ridmik Parser (BSD-3-Clause,
                third_party/ridmik-parser/); উপরে নিজের wrapper/candidate স্তর
  suggest/      Suggestion engine: composing candidate, next-word, emoji suggestion,
                ranking (frequency + recency + user dictionary)
  dictionary/   Built-in wordlist (নিজের তৈরি), user dictionary, contact suggestion
  panels/       Emoji, clipboard, quick text-edit, number pad panel
  voice/        SpeechRecognizer wrapper, permission ও error state
  themes/       Theme engine, নিজের theme gallery, theme builder (color/photo)
  settings/     Container app: onboarding (S01), layout picker, theme, suggestion,
                height/number-row settings (S12–S17)
  data/         Room DB, DataStore, repository
```

মূল নীতি: **layout হলো data, engine হলো code।** নতুন layout (Arabic/Chakma) যোগ মানে নতুন keymap ফাইল, engine বদল নয়।

## Database schema (Room, ফোনেই থাকে)

```
DictionaryWord   id, word, frequency, source (builtin|user|contacts),
                 last_used_at, layout_scope (bn|en|any)
                 constraint: (word, layout_scope) unique
                 index: word (prefix query), frequency DESC (ranking)

Bigram           id, prev_word, next_word, frequency, source (builtin|user)
                 constraint: (prev_word, next_word) unique
                 index: prev_word, frequency DESC   -- next-word suggestion

UserLearning     id, typed_roman, chosen_word, count, last_used_at
                 constraint: (typed_roman, chosen_word) unique
                 -- phonetic-এ ব্যবহারকারী কোন candidate বেছে নেয়, তা শেখে

ClipboardItem    id, text, copied_at, pinned (default false)
                 index: copied_at DESC
                 নীতি: সংখ্যা সীমিত (যেমন শেষ ৫০টা), pinned বাদে পুরনো মুছে যাবে;
                 sensitive text (password field থেকে) কখনোই সংরক্ষণ নয়

Theme            id, name, colors_json, background_image_path (nullable),
                 key_style, is_custom, created_at
                 constraint: একবারে একটাই applied theme (settings-এ id থাকে)

RecentEmoji      emoji, used_count, last_used_at
                 constraint: emoji primary key; index: last_used_at DESC
```

Settings (DataStore, DB নয়):

```
active_layout, enabled_layouts, height_portrait, height_landscape,
number_row (off|small|large), next_word_on, emoji_suggestion_on,
contact_suggestion_on, clipboard_on, voice_on, applied_theme_id,
key_sound_on, key_vibration_on, autocorrect_en (অযাচাইকৃত feature — design ধাপে সিদ্ধান্ত)
```

অনুমিত model সতর্কতা: recon-এর entity গুলো inferred; build-এর সময় device আচরণ দেখে schema বদলাতে পারে।

## Dictionary — সবচেয়ে বড় সৎ সীমা

- ওদের dictionary/prediction data নেওয়া যাবে না (proprietary)।
- নিজের wordlist বানাতে হবে: খোলা licence-এর বাংলা wordlist খুঁজে **licence যাচাই করে** তবেই ব্যবহার; licence অযাচাইকৃত হলে ব্যবহার নয়। কোন source ব্যবহার হবে তা build শুরুর আগে আলাদা যাচাই করে owner-কে জানানো হবে।
- Frequency/bigram data নিজে তৈরি/অনুমান করতে হবে; প্রথম version-এ suggestion-এর মান প্রতিষ্ঠিত keyboard-এর চেয়ে কম থাকবে — user learning দিয়ে ধীরে ধীরে বাড়বে।
- Contact-name suggestion: শুধু toggle on থাকলে, contacts permission নিয়ে, নাম ফোনের বাইরে যাবে না।

## Internal API (server API নেই — module-এর ভেতরের interface)

| Interface | Input | Output | কে ডাকে |
|---|---|---|---|
| `PhoneticEngine.transliterate(roman)` | Roman composing text | বাংলা candidate তালিকা (ranked) | ime, suggest |
| `SuggestionEngine.candidates(composing, prevWord)` | Composing text, আগের শব্দ | Word/next-word/emoji candidate | ime (suggestion strip) |
| `LayoutRepository.layout(id)` | Layout id | Keymap (rows, keys, long-press variant) | keyboard |
| `KeyboardController.commit(text)` / `setComposing(text)` | Text | Editor-এ commit/composing update | ime |
| `ClipboardRepository.recent()` / `add(text)` | — / text | Clipboard item তালিকা | panels, ime |
| `ThemeEngine.apply(themeId)` | Theme id | Keyboard পুনরায় আঁকা | settings, ime |
| `VoiceInput.start(lang)` | ভাষা (bn/en) | Partial/final text বা error state | panels/ime |
| `SettingsRepository.flow()` | — | Settings-এর live stream | সব module |

`skip` তালিকার feature-এর (brand asset, ওদের dictionary, install base) কোনো API নেই। GIF panel অযাচাইকৃত — v1 scope-এর বাইরে, owner চাইলে পরে যাচাই করে যোগ হবে।

## Build ক্রম (Full parity, ধাপে ধাপে — প্রতিটা ধাপে APK owner test)

1. **Vertical slice (M):** IME skeleton + onboarding (S01) + phonetic keyboard (S02) + English (S03) + spacebar swipe switch + basic suggestion strip + space commit। লক্ষ্য: ফোনে install করে আসল app-এ বাংলা টাইপ করা যায়।
2. **Must বাকি (M):** Jatiyo layout (S04), symbol layer (S06), settings home + layout picker (S12, S13), user dictionary learning-এর ভিত্তি।
3. **Should — typing/suggestion (M):** Probhat (S05), next-word + emoji suggestion, number row, cursor hold-drag, keyboard height settings (S17), suggestion settings (S16)।
4. **Should — panel (M):** Emoji panel (S08), clipboard (S10), quick text-edit (S11), number pad (S07)।
5. **Should — voice + theme (L):** Voice typing (S09, permission/error state সহ), নিজের theme gallery (S14) + theme engine।
6. **Could (M):** Theme builder (S15), contact suggestion, Arabic + Chakma layout (S13 add-on আকারে, নিজের keymap)।
7. **Parity audit + polish (M):** features.csv ধরে একে একে যাচাই (replica-diff), landscape, বড়/ছোট screen, performance (key press latency), privacy/data-safety বিবরণ, signed release APK।

প্রতিটা ধাপ শেষে: APK + কী test করতে হবে তার তালিকা owner-কে; owner-এর device test ছাড়া কোনো ধাপ "হয়েছে" বলা হবে না।

## ঝুঁকি

| ঝুঁকি | প্রভাব | মোকাবিলা |
|---|---|---|
| Phonetic engine-এ যুক্তাক্ষর/কার ভুল | মূল feature-ই অবিশ্বস্ত হবে | Engine আলাদা module + unit test-এর বড় তালিকা (শব্দ ধরে ধরে); owner-এর আসল টাইপিং দিয়ে যাচাই |
| Dictionary/prediction-এর মান কম | ব্যবহারকারী পুরনো keyboard-এ ফিরে যাবে | সৎ প্রত্যাশা, user learning, frequency tuning; licence-যাচাই করা wordlist |
| IME আচরণ app ভেদে আলাদা (composing, cursor, password field) | কিছু app-এ ভাঙা অভিজ্ঞতা | Password/sensitive field-এ suggestion/clipboard বন্ধ; জনপ্রিয় app-এ test তালিকা |
| Gesture conflict (swipe switch বনাম cursor drag) | ভুল করে layout বদলে যাওয়া | Threshold tuning, owner device test-এ ঠিক করা |
| Voice recognition ব্যর্থ/offline | Feature কাজ করছে না মনে হবে | পরিষ্কার error state, offline হলে আগেই জানানো |
| Clipboard-এ sensitive text জমা | Privacy ঝুঁকি | সীমিত সংখ্যা, password field বাদ, বন্ধ করার toggle, সব ফোনেই |
| Play Store IME permission review (পরে ছাড়লে) | Release দেরি/বাতিল | Permission ন্যূনতম, প্রতিটার কারণ পরিষ্কার; আগে সরাসরি APK |
| Scope L — মাঝপথে থেমে যাওয়া | অর্ধেক keyboard | ধাপে ধাপে usable APK; প্রতিটা ধাপ নিজে সম্পূর্ণ |

## v1-এ ইচ্ছা করে যা থাকবে না

- GIF panel — অযাচাইকৃত দাবি, Play তালিকায় নেই
- Account, cloud sync, ads, payment — owner সিদ্ধান্ত ছাড়া নয়
- iOS version — recon-এর বাইরে ছিল
- ওদের theme catalogue/asset-এর কোনো অনুলিপি

## Owner সিদ্ধান্ত বাকি (design ধাপের আগে/সঙ্গে)

1. Package নাম অনুমোদন (প্রস্তাবিত `xyz.repdoc.udckeyboard`; নাম ঠিক হয়েছে: UDC Keyboard)
2. কার জন্য: নিজের ব্যবহার / niche / সবার জন্য product
3. Dictionary source-এর licence যাচাইয়ের ফল দেখে অনুমোদন

## পাঁচ লাইনের সারাংশ

1. Stack: Kotlin native Android IME, custom View keyboard, Room + DataStore, backend নেই (offline)।
2. Schema: DictionaryWord, Bigram, UserLearning, ClipboardItem, Theme, RecentEmoji + DataStore settings।
3. Build ক্রম: vertical slice → must → should (typing/panel/voice-theme) → could → parity audit; প্রতিটা ধাপে owner device test।
4. সবচেয়ে বড় ঝুঁকি: phonetic engine-এর সঠিকতা আর dictionary-র মান — দুটোই নিজে বানাতে হবে।
5. পরের ধাপ: replica-design — owner এই plan review করার পর।
