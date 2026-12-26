# Recon — Ridmik Keyboard (clean-room)

- **অ্যাপ:** Ridmik Keyboard
- **Platform:** Android (প্রধান slice); iOS আছে বলে public listing-এ দেখা গেছে, এই recon-এ iOS scope-এর বাইরে
- **Slice:** Core loop — বাংলা/ইংরেজি টাইপিং IME (phonetic + fixed layout), suggestion, emoji/voice/clipboard, theme/settings
- **কার জন্য:** অযাচাইকৃত — owner সিদ্ধান্ত বাকি (নিজের ব্যবহার / niche / বিক্রির product)
- **তারিখ:** 2026-12-26
- **পদ্ধতি:** শুধু public store listing, official site, public review/search। কোনো code, asset, APK decompile, private API, screenshot কপি নয়।

## Core loop

ব্যবহারকারী যেকোনো app-এর text field-এ tap করে → keyboard ওঠে → Roman হরফে phonetic লিখে বাংলা পায়, অথবা Jatiyo/Probhat fixed layout-এ সরাসরি বাংলা লেখে → উপরে suggestion/next-word থেকে বেছে বা space দিয়ে শব্দ commit করে → spacebar swipe / language key দিয়ে বাংলা↔English বদলে একই message-এ মিশিয়ে লেখে। পাশাপাশি emoji, voice, clipboard, number pad একই surface থেকে।

কেন টিকে থাকে (অনুমান, public feature তালিকা থেকে): phonetic অভ্যাস + prediction-এর গতি + theme personalization। আয়ের মডেল public listing-এ free (Price: 0 USD, Play fetched 2026-12-26); ads/in-app purchase আছে বলে third-party source বলেছে — অযাচাইকৃত, Play fetched text-এ নিশ্চিত হয়নি।

## Sumber / Sources

| sumber | URL | yang didapat | bisa diakses? |
|---|---|---|---|
| Google Play listing | https://play.google.com/store/apps/details/Ridmik_Keyboard?id=ridmik.keyboard&hl=en_GB | 14 feature, permission ব্যাখ্যা, rating 4.169… (561,164 ratings), price 0 USD; crawled 2026-12-26 | ya |
| Official site | https://ridmik.com/keyboard | Avro/Jatiyo/Probhat/Arabic/Chakma, theme builder, দাবি: since 2012, 180M+ downloads, 50M+ MAU, typing phone-এর বাইরে যায় না | ya |
| Official home | https://ridmik.com/ | spacebar swipe layout switch, predictive + voice, 100+ themes দাবি | search snippet only |
| Bangla guide (third-party) | https://bdictclub.net/write-bangla-with-ridmik-keyboard/ | phonetic mapping উদাহরণ, setup ধাপ, spacebar swipe | search snippet only |
| LearnType (third-party) | https://learntype.app/resources/ridmik-keyboard | setup ধাপ, Bangla/English toggle, GIF দাবি | search snippet only; GIF Play তালিকায় নেই — অযাচাইকৃত |
| Dissent/privacy (third-party) | https://gameappchecker.com/app/ridmik.keyboard | ads/tracker/IAP দাবি, sensitive permission flag, voice fail review | search snippet only — অযাচাইকৃত |
| Help center / changelog / public API | — | পাওয়া যায়নি এই recon-এ | tidak — অযাচাইকৃত |
| নিজের account/device-এ চালিয়ে দেখা | — | করা হয়নি | tidak |

### সংখ্যার বিরোধ (লুকানো হয়নি)

- Rating: Play fetched **4.17 (561,164)** vs official site **4.5, 500K+ reviews** — দুটোই 2026-12-26-এ দেখা; কোনটা হালনাগাদ অযাচাইকৃত।
- Installs: official **180M+** vs third-party **100,000,000+ / 190 million** — অযাচাইকৃত।
- Privacy: official/Play দাবি personal data collect করে না, typing phone ছাড়ে না; third-party দাবি ads+tracker+data-safety collected 3 — বিরোধ, অযাচাইকৃত। Clone-এর জন্য শিক্ষা: নিজের privacy দাবি যাচাইযোগ্য রাখতে হবে।

## Inventaris layar / Screen inventory

> নিচের screen গুলো public feature তালিকা থেকে **অনুমিত** (inferred) — device-এ চালিয়ে screenshot যাচাই হয়নি। ID স্থির রাখা হলো পরের ধাপের জন্য।

| ID | layar | rute / cara mencapai | tujuan | komponen kunci | state yang terlihat |
|---|---|---|---|---|---|
| S01 | Onboarding / enable keyboard | app খুললে প্রথমবার | IME enable + default করা | ধাপ নির্দেশ, Settings deep-link বাটন | not-enabled, enabled-not-default, done |
| S02 | Keyboard — phonetic (Avro-style) | যেকোনো text field tap | Roman→বাংলা টাইপিং | key grid, suggestion strip, spacebar (swipe=layout switch, hold-drag=cursor), backspace, enter, emoji/voice key | composing, suggestion empty/filled, caps, landscape |
| S03 | Keyboard — English | spacebar swipe / language toggle | English টাইপিং | QWERTY grid, suggestion strip | caps, autocorrect অযাচাইকৃত |
| S04 | Keyboard — Jatiyo (National) layout | layout switch | fixed বাংলা টাইপিং | বাংলা key grid, long-press variant (অনুমিত) | composing |
| S05 | Keyboard — Probhat layout | layout switch | fixed বাংলা টাইপিং | বাংলা key grid | composing |
| S06 | Symbol / number layer | ?123 key (অনুমিত) | চিহ্ন ও সংখ্যা | symbol grid | — |
| S07 | Number pad | feature তালিকা থেকে | দ্রুত সংখ্যা | pad grid | — |
| S08 | Emoji panel | emoji key | emoji বাছাই | category tab, grid, recent (অনুমিত) | recent empty/filled |
| S09 | Voice typing | mic key | continuous voice→text | mic state, listening UI | permission denied, listening, error/no-internet |
| S10 | Clipboard panel | clipboard key (অনুমিত) | recent copied text paste | list, delete/pin অযাচাইকৃত | empty, filled |
| S11 | Quick text-edit panel | edit key (অনুমিত) | cursor/select/copy/paste | arrow/select বাটন | — |
| S12 | Settings home (container app) | app icon | সব setting-এর hub | list: layout, theme, suggestion, height… | — |
| S13 | Layout / language picker | settings | Avro/Jatiyo/Probhat/Arabic/Chakma বাছাই | radio list, add-on toggle | add-on not-installed অযাচাইকৃত |
| S14 | Theme store / gallery | settings | theme বাছাই | theme card grid, preview | downloaded/applied অযাচাইকৃত |
| S15 | Theme builder | settings | নিজের theme বানানো (official site) | color/photo picker, preview keyboard | editing, saved |
| S16 | Suggestion / dictionary settings | settings | next-word, emoji suggestion, contact suggestion on/off | toggle list | — |
| S17 | Height / number-row settings | settings | portrait/landscape height, number row size | slider, toggle | preview |

মোট: **17 screen** (সবই inferred; S02 core)।

## Alur pengguna / Flows

```
F01 Setup: S01 -> system Settings enable -> default select -> S02
    edge: permission/IME warning, default অন্য keyboard-এ ফিরে যাওয়া
F02 Phonetic টাইপিং: S02 composing -> suggestion strip -> tap/space commit -> next-word suggestion
    edge: ভুল transliteration, conjunct (যুক্তাক্ষর), English শব্দ মাঝখানে
F03 Language switch: S02 --spacebar swipe--> S03 --swipe--> S02
    edge: cursor-drag বনাম swipe gesture conflict
F04 Fixed layout টাইপিং: S04/S05 -> commit
F05 Emoji: S02 -> S08 -> insert -> S02 ; emoji suggestion strip-এও আসে
F06 Voice: S02 -> S09 (mic+internet permission) -> text insert
    edge: permission denied, offline, recognition fail (review-এ অভিযোগ আছে)
F07 Clipboard/edit: S02 -> S10/S11 -> paste/select -> S02
F08 Theme: S12 -> S14 বাছাই অথবা S15 builder -> apply -> S02 preview
F09 Settings tune: S12 -> S13/S16/S17 -> S02-তে প্রতিফলন
```

Happy path click: F02-তে শব্দপ্রতি 0 অতিরিক্ত click (space commit) — clone-এর লক্ষ্য এটাই ধরে রাখা। মোট **9 flow**।

## Komponen / Components

| nama | varian | state | dipakai di layar |
|---|---|---|---|
| Key | letter, function, spacebar, enter, backspace | normal, pressed, long-press popup (অনুমিত), disabled | S02–S07 |
| Suggestion strip | word, next-word, emoji | empty, filled, composing-highlight | S02–S05 |
| Spacebar gesture | swipe=layout, hold-drag=cursor | — | S02–S05 |
| Panel sheet | emoji, clipboard, edit, number pad | open/closed | S07,S08,S10,S11 |
| Toggle row | — | on/off | S13,S16,S17 |
| Slider row | height | — | S17 |
| Theme card | store, builder preview | applied, not-applied | S14,S15 |
| Permission prompt | mic, contacts | granted/denied | S09,S16 |

## Model data yang disimpulkan / Inferred data model

```
Layout        id, name (avro|jatiyo|probhat|english|arabic|chakma), keymap, enabled
              bukti: Play feature 1,2,12; official writing methods
              kepercayaan: tinggi (নাম), keymap বিস্তারিত অযাচাইকৃত
DictionaryWord word, frequency, source (builtin|user|contacts), last_used
              bukti: Play permission — user dictionary read/write, contacts suggestion, learned words storage
              kepercayaan: sedang
Suggestion    composing_text -> candidates[], next_word_candidates[], emoji_candidates[]
              bukti: Play feature 6,7
              kepercayaan: sedang; ranking algorithm অজানা — নিজে বানাতে হবে
Theme         id, name, colors, background_image?, key_style, is_custom
              bukti: Play feature 5; official theme builder
              kepercayaan: sedang
ClipboardItem text, copied_at, pinned? 
              bukti: Play feature 10
              kepercayaan: rendah (pin অযাচাইকৃত)
Settings      layout, height_portrait, height_landscape, number_row (off|small|large),
              next_word_on, emoji_suggestion_on, contact_suggestion_on
              bukti: Play feature 9,13,14 + permission ব্যাখ্যা
              kepercayaan: tinggi
```

মোট entity: **6**।

## Matriks fitur

`features.csv` দেখুন (একই folder)।

## Yang tidak bisa di-clone / Out of scope

| item | alasan |
|---|---|
| Ridmik নাম, logo, theme asset, store-এর theme catalogue | অন্যের IP/asset — clean-room-এ নেওয়া যাবে না |
| তাদের dictionary/prediction data ও learned model | proprietary data; নিজের wordlist বানাতে হবে |
| 180M install base, brand trust, default-keyboard অভ্যাস | network/brand — clone করা যায় না |
| Google voice recognition service নিজে | third-party service; Android SpeechRecognizer ব্যবহার করা যায়, service-টা নয় |
| Emoji font/set-এর নির্দিষ্ট artwork | system emoji ব্যবহার; তাদের asset নয় |
| Arabic/Chakma add-on-এর তাদের data pack | নিজে বানালে তবেই |

## Ukuran proyek / Size

- Layar: 17 (inferred)
- Alur: 9
- Entitas: 6
- Bagian tersulit: 1) Phonetic transliteration engine + যুক্তাক্ষর/কার সঠিক handling 2) Bangla dictionary + next-word prediction quality (data-ই আসল সম্পদ) 3) Android IME আচরণ সব app-এ (composing region, cursor, landscape, gesture conflict) নির্ভরযোগ্য করা
- Ukuran: **L** (full parity হলে XL-এর দিকে); শুধু core slice (S01,S02,S03,S08,S12,S13 + basic suggestion) হলে **M**

## Ringkasan lima baris

1. Core loop: phonetic/fixed layout-এ বাংলা টাইপিং + suggestion commit + spacebar-swipe language switch।
2. Layar dan alur: 17 screen (inferred), 9 flow।
3. Tiga bagian tersulit: phonetic engine, prediction dictionary data, IME reliability।
4. Di luar scope: brand/asset/theme catalogue, তাদের dictionary data, install base।
5. Berikutnya: replica-architect — owner review-এর পর।
