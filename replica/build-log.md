# Build log — UDC Keyboard

Compile শুধু GitHub Actions-এ (owner নির্দেশ, local compile নয়)।

## v0.1.0 — vertical slice (phase 1), 2026-12-26

- Onboarding (S01): enable + default বেছে নেওয়া, test field, light/dark-navy theme toggle, BSD licence credit।
- IME: phonetic (অভ্র, Ridmik Parser BSD-3-Clause) + English, spacebar swipe-এ layout বদল, suggestion strip-এ বাংলা candidate, space/tap-এ commit।
- Symbol layer (?123), ছোট emoji grid, corner hint + long-press, backspace long-press repeat।
- Package `xyz.repdoc.udckeyboard`, compileSdk 34, minSdk 24, AGP 8.5.2, Kotlin 2.0.20, Gradle 8.9, JDK 17 (Actions)।
- কোনো permission নেই, internet নেই।
- Actions run: 51986182397 — success (commit 29d2a47; প্রথম run 51985956351 fail করেছিল `java.exclude` DSL error-এ, abac06e-তে fix)। APK artifact: app-debug.apk, 847159 bytes, sha256 185fd9efe54a10a5605fbf9d5af64a7ca82350fb1539658d22888fea59e6def9।
- README ও app UI সবসময় English (owner নির্দেশ 2026-12-26); বাংলা শুধু suggestion/typed content, spacebar-এ অভ্র, দাঁড়ি key।
- Device test: owner-এর ফোনে বাকি — test ছাড়া "হয়েছে" নয়।

## v0.1.1 — owner screenshot fix, 2026-12-27

Owner phone screenshot (2026-12-27 00:01 Dhaka) থেকে ৪টা defect fix:
- Right-edge key cut-off ('l', backspace): root cause ছিল 9-key row-এ wider unit + half-unit centering offset, row screen-এর বাইরে যেত। এখন 10-key row থেকে একটাই unit; inset 9-key row centred, বাকি সব row (10-key/shift/bottom/symbol/emoji) দুই পাশে সমান gap padding দিয়ে ঠিক width-এ fit — layout math সব row/width-এ simulation দিয়ে যাচাই।
- Onboarding compact: title 26→20sp, heading 18→15sp, body 15→13.5sp, button 16→14sp, padding/margin কম।
- দাঁড়ি (।, U+0964) key: 24sp + bold, যাতে '|' না লাগে।
- Emoji button: ☺ + U+FE0E text presentation — monochrome outline, colored emoji নয়।
- versionCode 2, versionName 0.1.1। Actions run 51986712753 — success (commit 2d2dfe2)। APK 847615 bytes, sha256 4ce61ea1fe6cc429a715924b517697b2a4a8975f0efe1cc83f17cbc8695e78b8।
- Device test: owner-এর ফোনে আবার যাচাই বাকি।

## v0.2.0 — phase 2: Jatiyo + settings, 2026-12-27

- Jatiyo (National, S04): BDS 1738 keymap। Source cross-check: (1) xkeyboard-config `symbols/bd` (BCC specification-ভিত্তিক, Jamil Ahmed 2006) — https://songdongsheng.one/xkeyboard-config-2/symbols/bd ; (2) EveryKeyboard National chart — https://everykeyboard.com/bengali-keyboard ; (3) LearnType Jatiya course home-row (া=H, ক=J, ত=K, দ=L, hasanta=G)।
- Conflict flagged: একটি third-party macOS port (almamunhossen/National-BSTI-Keyboard) F/H উল্টো দিয়েছে (F=া, H=ব); xkb/EveryKeyboard/LearnType তিনটাই F=ব/ভ, H=া/অ — standard-টাই নেওয়া হয়েছে। Owner device test-এ যাচাই বাকি।
- Mobile রূপ: Q–P / A–L / Z–M সারি, shift layer-এ variant (corner hint-এ shift অক্ষর, long-press-এও বসে), shift একবারের (one-shot), spacebar-এ "জাতীয়", period key-তে দাঁড়ি। Automatic vowel forming: শব্দের শুরুতে কার দিলে স্বরবর্ণ (া→আ, ি→ই ইত্যাদি), ব্যঞ্জনের পরে কার-ই থাকে (m17n bn-national-jatiya আচরণ অনুসরণ)।
- Spacebar swipe cycle: অভ্র → জাতীয় → English → অভ্র (enabled layout অনুযায়ী)।
- Settings home (S12) + layout picker (S13): Setup steps, Layouts toggle (কমপক্ষে একটা on থাকতেই হবে — guard), Theme, Learned words, About & licences। UI English।
- User dictionary foundation: plain SQLiteOpenHelper (Room নয় — নতুন dependency এড়াতে, সিদ্ধান্ত এখানে লেখা রইল), `learned_words(roman, bangla, count, last_used)`; phonetic commit-এ লেখা হয়, settings-এ count + Clear বাটন। Suggestion-এ এখনো ব্যবহার হয় না (phase 3)।
- versionCode 3, versionName 0.2.0।
- Actions run 51987497287 — success (commit c08658f)। APK 853639 bytes, sha256 2af269303d2b5006bf95517bc0470c32e3481db8f8ee2ecbf37ce47c8b675142।
- Device test: owner-এর ফোনে বাকি (Jatiyo key position সহ)।

## v0.3.0 — phase 3: Probhat + suggestion + popup + space cursor + Advanced, 2026-12-27

- Probhat (প্রভাত, S05): keymap source cross-check — (1) xkeyboard-config `bd(probhat)` যা `in(ben_probhat)` include করে (https://gitlab.freedesktop.org/stev47/xkeyboard-config/-/commit/12c502f319f4d8cf11b88c0a25158d74e738967d — AD09 ও/ঔ, AD10 প/ফ, AC01 া/অ, AC08 ক/খ, AC09 ল/ং, AB06 ন/ণ, AB07 ম/ঙ, AB09 ।/ঁ, AB10 ্/? ইত্যাদি); (2) KeysLingo Probhat chart (https://keyslingo.com/cheat-sheets/bangla-probhat — q দ/ধ, w ূ/ঊ, e ী/ঈ, r র/ড়, t ট/ঠ, y এ/ঐ, u ু/উ, i ি/ই, o ও/ঔ, p প/ফ, [ ে/ৈ, ] ো/ৌ, a া/অ, s স/ষ, d ড/ঢ, f ত/থ, g গ/ঘ, h হ/ঃ, j জ/ঝ, k ক/খ, l ল/ং, z য়/য, x শ/ঢ়, c চ/ছ, v আ/ঋ, b ব/ভ, n ন/ণ, m ম/ঙ)। দুই source সব letter key-তে মিলেছে, conflict নেই।
- Mobile রূপ: physical সারি অনুযায়ী 12 (q–]) / 9 (a–l) / 9 (z–/) key, shift/backspace দুই পাশে। Adaptation (নিজের সিদ্ধান্ত, লেখা রইল): comma key (AB08)-তে সরাসরি ৃ (comma bottom row-তে আছে), period key (AB09)-তে ।/shift-এ ঁ, slash key (AB10)-তে ্/shift-এ ?। AltGr স্তর (7-এ ঞ, 8-এ ৎ, মুদ্রা চিহ্ন) এই সারিতে নেই — ঞ/ৎ ?123 layer-এ দেওয়া হয়েছে। Layout picker-এ Probhat default OFF (swipe cycle ছোট রাখতে), চালু করলে cycle: অভ্র → জাতীয় → প্রভাত → English। Spacebar-এ "প্রভাত"। কার-এর automatic vowel forming Jatiyo-র মতোই।
- Suggestion strip: "UDC Keyboard" placeholder গেছে। Phonetic-এ candidate: parser conversion প্রথমে (Show typed word on থাকলে typed Roman প্রথমে), তারপর learned words (roman prefix, count অনুযায়ী), তারপর নিজের সাজানো 370 শব্দের common list (Bangla prefix match; কোনো বাইরের dictionary data নয়)। Tap করলে commit + space; space দিলে সবসময় parser conversion commit হয়। অন্য layout-এ strip-এ toolbar: বাঁয়ে layout নাম, ডানে ⚙ gear (app খোলে) — ভুয়া suggestion নেই। Next-word/bigram এই phase-এ নেই।
- Key popup: key চাপলে উপরে বড় করে অক্ষর, ছাড়ার পর dismiss delay অনুযায়ী থাকে।
- Space cursor: spacebar দ্রুত swipe (>48dp, delay-র আগে ছাড়লে) = layout বদল; delay (default 1000ms) পেরিয়ে ধরে রাখলে cursor mode, তারপর drag-এ cursor সরে (step threshold = 2400/speed dp, speed default 150 → 16dp/অক্ষর)। Cursor mode-এ ছাড়লে space বসে না।
- Advanced settings (English UI, সব SharedPreferences-এ, feature থাকলে সত্যিই কাজ করে): Key popup dismiss delay (Default/100/200/300ms), Keypress vibration on/off (default on) + duration (5–40ms, default 15), Keypress sound on/off (default off) + volume (Low/Medium/High), Key long press delay (200/300/400/500, default 300 — backspace repeat শুরুর delay-ও এটাই), Space cursor long press delay (500/750/1000/1500, default 1000), Space cursor speed (50–300, default 150), Emoji for physical keyboard (default on — physical Alt key চাপলে emoji panel; hardware keyboard ছাড়া যাচাই অসম্ভব), Show typed word (default off), Voice typing engine (system থেকে recognizer তালিকা পেলে সেগুলো, নইলে "System default" শুধু; voice input phase 5-এ, এখন শুধু পছন্দ সংরক্ষিত — ভুয়া নয়)।
- Permission: VIBRATE যোগ হয়েছে (keypress vibration-এর জন্য) — এটাই একমাত্র permission, internet এখনো নেই।
- Owner screenshot (v0.2.0) ত্রুটি fix: (a) দাঁড়ি key font glyph-এর বদলে canvas-এ নিজে আঁকা tapered stroke; (b) কার key-তে dotted circle বাদ — no-break space base দিয়ে পরিষ্কার চিহ্ন; (c) toolbar placeholder গেছে (উপরে); (d) test field-এ no-suggestions inputType — লাল spellcheck underline আর আসবে না।
- versionCode 4, versionName 0.3.0।
- Device test: owner-এর ফোনে বাকি।
- Dictionary (owner direction, same phase): Gboard নিজে proprietary, তার code/binary নেওয়া হয়নি; AOSP LatinIME/HeliBoard code-ও নেওয়া হয়নি (HeliBoard GPL-3.0)। ব্যবহার হয়েছে শুধু data: Helium314/aosp-dictionaries-এর Bangla main wordlist — licence নিজে যাচাই করা: repo README line 30 (Bangla main, 147962 entries, "source lists under CC BY 4.0") + `wordlists/main_bn.source` ("based on word lists from the Leipzig Corpora Collection, then thoroughly proofread and corrected; license: source lists under CC BY 4.0")। Combined file download করে যাচাই: ঠিক 147,962 word, header-এ "Bangla dictionary by Md. Rifat Hasan Jihan"। সেখান থেকে frequency অনুযায়ী top 25,000 শব্দ (Bangla script, ≥2 অক্ষর) `app/src/main/assets/bangla_words.txt`-এ (535,591 bytes raw, APK-তে compress হবে)। Suggestion ক্রম: conversion → learned → dictionary (frequency rank) → নিজের 370 শব্দ। Bigram/next-word data source-এ আছে, এই version-এ নেওয়া হয়নি।
- Credits: app-এ আলাদা "Credits" section (owner নির্দেশ) — Ridmik Parser (BSD-3-Clause), Bangla dictionary (CC BY 4.0 attribution + changes), Jatiyo/Probhat standard, নিজের code-এর বিবৃতি। `THIRD_PARTY_NOTICES.md` sync করা।
- Actions run 51989130666 — success (commit d8944cb; আগের run 51988711944-ও success ছিল dictionary যোগের আগে)। APK 1062620 bytes, sha256 605eb6efd85ac43f3e96514e4d7d63a106b8e238de06a0352ec96ed0128eb412।

## v0.4.0 — phase 4: clipboard + quick-edit + number row + next-word, 2026-12-27

Owner অনুমোদন: clipboard + quick-edit + number row। সঙ্গে দুটো owner addition: long-press x/c cut/paste ("লং প্রেস x/c কাট পেস্ট চাই") আর shift আচরণ (single tap one-shot, double tap caps lock)।

- Clipboard panel: strip-এর toolbar icon (composing অবস্থায়ও ডান ধারে icon থাকে) থেকে panel খোলে, key area-র জায়গায়। Recent copied text SQLite-এ (`clipboard_items`), unpinned সর্বোচ্চ 30টা, dedupe (একই text আবার copy হলে timestamp refresh, pin থাকে), tap = paste (commitText), pin/unpin (pinned "Clear"-এও থাকে), delete icon বা long-press = মুছে ফেলা, "Clear" = সব unpinned মোছা। Empty state English-এ। সব local, internet permission নেই।
- Clipboard capture-এর সৎ সীমা: Android background app-কে clipboard পড়তে দেয় না। তাই capture হয় শুধু IME window visible থাকলে — primary-clip changed callback, input view start/show, আর panel খোলার সময়। অন্য keyboard চালু থাকা অবস্থায় বা keyboard বন্ধ থাকতে copy করলে সেটা এই keyboard পরের বার খোলার সময় ধরা পড়তে পারে, তার আগে নয়। Password field-এর text কখনো store হয় না (editor type check)।
- Quick-edit panel: toolbar-এর ✎ icon থেকে panel — cursor arrow (←↑↓→), Home/End, Select word, Select all, Cut/Copy/Paste, Delete word। InputConnection দিয়ে: key event, `performContextMenuAction`, select word/delete word নিজের হিসাব (extracted text / cursor-এর আগের text)। Label English, emoji UI নয়।
- Long-press x/c/v: x = Cut, c = Copy, v = Paste (owner x/c বলেছেন, v=paste স্বাভাবিক তৃতীয়টা — owner চাইলে বাদ দেওয়া যাবে)। অভ্র + English letter layout-এ। যাচাই করা: x/c/v key-তে কোনো corner-hint character ছিল না (hint শুধু z/b/n/m-এ), তাই কিছু হারায়নি। Long-press fire হলে popup-এ Cut/Copy/Paste লেখা দেখায়, ছাড়লে letter বসে না। Composing অবস্থায় আগে phonetic শব্দ commit হয়, তারপর action — selection-এর উপর কাজ করে; selection না থাকলে Cut/Copy কিছু করে না (আগে select করতে হবে)।
- Shift: single tap = one-shot (পরের এক অক্ষর, সব layout-এ — English-এও এখন এক অক্ষর পরেই off), 300ms-এর মধ্যে double tap = caps lock (English caps + বাংলা layout-এর shift variant দুটোই persistent), caps lock অবস্থায় single tap = off। Visual: one-shot = accent রঙের ⇧ + হালকা highlight, caps lock = ভরা accent background + সাদা ⇧ + নিচে underline bar — এক নজরে আলাদা।
- Number row: settings toggle "Number row", default OFF (on হলে keyboard লম্বা হয়)। বাংলা layout-এ (অভ্র/জাতীয়/প্রভাত) বাংলা অঙ্ক ১–০, English-এ Latin 1–0; long-press-এ অন্য script-এর অঙ্ক (corner hint-এ দেখা যায়)। Symbol/emoji layer-এ number row আসে না। Layout math simulation দিয়ে যাচাই: সব row type (number 10-key সহ) 320/360/393/412/800/1280dp width-এ fit, দুই পাশে সমান padding — v0.1.1 cut-off bug ফিরবে না।
- Next-word suggestion: licence আবার যাচাই (aosp-dictionaries README: Bangla main, next-word data yes, 147,962 words, "source lists under CC BY 4.0")। Combined file থেকে top-25,000 dictionary শব্দের মধ্যে যাদের bigram আছে (7,543 শব্দ, প্রতি শব্দে সর্বোচ্চ 4টা next word, source order) `bangla_bigrams.txt`-এ (452,080 bytes raw)। অভ্রতে শব্দ + space commit-এর পর strip-এ next-word candidate: আগে user-learned bigram (`user_bigrams` table, নিজের লেখা থেকে শেখে), তারপর bundled data। Tap = commit + space + pair শেখা, তারপর পরের শব্দের candidate। Credits section + THIRD_PARTY_NOTICES.md হালনাগাদ।
- Toolbar strip: layout নাম বাঁয়ে, ডানে clipboard / quick-edit (✎) / settings gear (⚙)। Composing অবস্থায় suggestion-ই প্রধান, ডান ধারে শুধু clipboard icon থাকে; quick-edit/gear composing শেষ হলে ফিরে আসে।
- DB version 2: `user_bigrams` + `clipboard_items` table যোগ, learned words অক্ষত থাকে (migration CREATE TABLE IF NOT EXISTS)।
- versionCode 5, versionName 0.4.0।
- Device test: owner-এর ফোনে বাকি।
- Owner addition: ?123 symbol layer-এ ৎ-এর জায়গায় ? main key (আগে symbol layer-এ ? ছিলই না), ৎ long-press-এ (corner hint-এ দেখা যায়) — হারায়নি।
- Owner addition: n long-press অভ্রতে ঃ (বিসর্গ U+0983), English layout-এ : (colon) — corner hint-ও mode অনুযায়ী বদলায়।
- Owner fix: অভ্রতে `ingreji` লিখলে parser ভুল করে ইং্রেজি দিত, ঠিক হলো ইংরেজি। নিজের roman->Bangla override map (parser-এর আগে check হয়, তাই composing/suggestion/space-commit সব জায়গায় ঠিক রূপ) — `ingreji` → ইংরেজি, `ingrejite` → ইংরেজিতে। Map বাড়ানো যাবে, owner জানালে যোগ হবে। Dictionary-তে ইংরেজি আগেই ছিল (bangla_words.txt line 166 যাচাই করা)।
- Actions run 51991115529 — success (commit 90f4d1f; আগের run 51990714056 ও 51990976388-ও success ছিল owner addition-গুলোর আগে/মাঝে)। APK 1243995 bytes, sha256 e92f8eff677aa9720264f1ba5d8478a38d250bbb9f00caef7310ce8b64196840।

## v0.4.1 — ?123 number/symbol layer rearranged (owner reference), 2026-12-27

Owner reference screenshot (local only, `replica/screens/`, push হয়নি) অনুযায়ী number layout এরকম হবে — শুধু functional key arrangement নেওয়া হয়েছে, রঙ/theme নিজের (light default, dark-navy option আগের মতোই)।

- Row 1 (digits): বাংলা layout-এ (অভ্র/জাতীয়/প্রভাত) main ১ ২ ৩ ৪ ৫ ৬ ৭ ৮ ৯ ০, corner hint 1–0, long-press-এ Latin অঙ্ক; English layout-এ main 1–0, hint ১–০, long-press-এ বাংলা অঙ্ক। Number row-এর একই logic (`numberRow()`)।
- Row 2: @ # ৳ % & * - + ( ) — long-press: ৳→$, *→★, -→_, (→<, )→> (corner hint-এ দেখা যায়)।
- Row 3: চওড়া "=\<" key (tap =, long-press \; < পাওয়া যাবে ( long-press-এ), তারপর ! " ' : ; / ? আর চওড়া backspace।
- Bottom row আগেরটাই: ABC toggle, emoji, comma, spacebar-এ layout নাম, বাংলা layout-এ দাঁড়ি (।) / English-এ ., enter। Reference-এ দুই mode-এই . key — এখানে বাংলা mode-এ দাঁড়ি রাখা হয়েছে (আগের সিদ্ধান্ত), এটাই একমাত্র পার্থক্য।
- ৎ এখন : long-press-এ (v0.4.0-র ? long-press বাতিল, ? এখন plain key); ঞ ; long-press-এ — কোনোটাই হারায়নি।
- Layout math simulation: সব row (10/10/9-wide/bottom) 320/360/393/412/800/1280dp width-এ দুই পাশে সমান 4dp padding-এ fit — cut-off নেই।
- versionCode 6, versionName 0.4.1।
- Device test: owner-এর ফোনে বাকি।
- Actions run 51991389597 — success (commit 0c9305f)। APK 1244047 bytes, sha256 27ce1dc1837b12d2f84455ff133674e535e11e44c3ca48e0ccbe2a437791e4b0। Owner-কে দেওয়ার আগেই নিচের v0.4.2 addition এসেছে, তাই test হবে v0.4.2 দিয়ে (v0.4.1-এর সবকিছু ওতেই আছে)।

## v0.4.2 — long-press x/c/v সব লেখায় (owner addition), 2026-12-27

Owner: "xcv লং প্রেসে সব লেখা কপি কাট করবে"।

- Long-press x = সব select করে Cut, c = সব select করে Copy, v = সব select করে Paste (clipboard দিয়ে সব বদলে যাবে)।
- কিন্তু আগে থেকেই selection থাকলে শুধু ওই selection-এর উপরই কাজ হবে — selection override হবে না।
- Popup label: selection না থাকলে "Cut all" / "Copy all" / "Paste all", selection থাকলে শুধু "Cut" / "Copy" / "Paste" (selection অবস্থা service থেকে `onUpdateSelection` দিয়ে view-তে যায়; action-এর সময় service আবার যাচাই করে)।
- Composing থাকলে আগের মতোই আগে শব্দ commit, তারপর action।
- খালি field-এ cut/copy কিছু করে না; clipboard খালি থাকলে paste-all selection ছোঁয় না; খালি field-এ paste-all সাধারণ paste-ই করে।
- Quick-edit panel-এর Cut/Copy/Paste আগের মতোই selection-এর উপর (বদলায়নি)।
- এটা v0.4.0-র আচরণ বাতিল করে, যেখানে selection ছাড়া cut/copy কিছুই করত না।
- versionCode 7, versionName 0.4.2।
- Device test: owner-এর ফোনে বাকি।
- Actions run 51991712827 — success (commit 4704e86)। APK 1244719 bytes, sha256 89a338b240f0c3da6280015de490eb4e3bf4a917a8366a46d3a17c67b15a33fd।

## v0.5.0 — full emoji panel (owner reference), 2026-12-27

Owner reference screenshot (local only, `replica/screens/reference-emoji.jpg`, push হয়নি) দেখে "ইমুজি" — পুরো emoji panel চাই। শুধু functional structure নেওয়া হয়েছে, রঙ/theme নিজের (light default, dark-navy option)।

- ছোট 30-emoji grid বাতিল। নতুন panel পুরো keyboard surface জুড়ে: উপরে category tab bar (Recent ◷ + 9 category icon, selected-এ accent underline), মাঝে scrollable grid, নিচে bottom bar (ABC = আগের layout-এ ফেরা, মাঝে category নাম English-এ, ডানে ⌫ backspace — long-press-এ repeat)।
- Emoji data নিজের সাজানো (`EmojiData.kt`): standard Unicode codepoint, কোনো bundled image বা বাইরের dataset নয়, system emoji font render করে। মোট **1,527টা** fixed emoji — Smileys 126, People 313, Animals & nature 195, Food & drink 124, Activities 85, Travel & places 125, Objects 218, Symbols 247, Flags 94 (🇧🇩 সবার আগে)। Category-র ভেতরে duplicate নেই (script দিয়ে যাচাই)।
- Recent: SharedPreferences-এ (শুধু ফোনে), most-recent-first, dedupe, সর্বোচ্চ 60টা। Panel খোলে Recent-এ (থাকলে), নইলে Smileys-এ। Recent খালি থাকলে English empty-state লেখা।
- Grid: portrait-এ ~9 column (width অনুযায়ী 7–16), vertical scroll, ডান ধারে scroll indicator। Tap = emoji commit + recent-এ যোগ। Panel-এর height আগের layout-এর সমানই (number row on থাকলেও) — খুললে/বন্ধে লাফ নেই। Layout math simulation: 320–1280dp width-এ tab/grid/variant bar fit, cut-off নেই।
- Skin tone: হাত/মানুষ emoji (101টা base) long-press করলে variant bar আসে — মূল emoji + 5টা tone, tap-এ commit। ZWJ sequence-এ tone variant নেই (শুধু single-codepoint base)।
- Backspace এখন পুরো emoji একবারে মোছে (surrogate pair, skin-tone, ❤️-এর variation selector, ZWJ sequence, flag জোড়া, keycap) — আগে অর্ধেক surrogate থেকে যেতে পারত। বাংলা অক্ষর/কার আগের মতোই এক codepoint করে মোছে।
- **হয়নি (সৎ):** GIF/sticker tab নেই — ওগুলোর জন্য internet content লাগে, app-এ internet permission নেই, ভুয়া tab দেওয়া হয়নি। Emoji search নেই (keyword map এখনো বানানো হয়নি)। Toolbar-এ আলাদা emoji icon নেই — bottom row-র ☺ button থেকেই panel খোলে (physical keyboard Alt-ও আগের মতো)।
- versionCode 8, versionName 0.5.0।
- Device test: owner-এর ফোনে বাকি।
- Owner addition (একই v0.5.0 build-এ, emoji কাজের পরের commit): app UI redesign — owner mockup (local only, `replica/screens/reference-app-ui.png`, push হয়নি) অনুযায়ী "iOS + HyperOS V4 mixed" style। MainActivity নতুন করে: হালকা নীল gradient + নরম wave background (canvas-এ নিজে আঁকা), সাদা rounded card (24dp radius, হালকা border + shadow), নীল accent #0B63E5, iOS-style toggle (নীল on / ধূসর off, নিজের ToggleView)। Header-এ নীল icon tile (সাদা keyboard glyph + সরলীকৃত বাংলাদেশ মানচিত্রের silhouette — নিজের approximate polygon, হুবহু মানচিত্র নয়), "UDC Keyboard" + subtitle (Probhat সহ, mockup-এ ছিল না)। Status card: default হলে সবুজ tint + সবুজ check circle + "Default Keyboard / UDC Keyboard is now your default keyboard."; না হলে একই card-এ step 1/2 + দুটো button — onboarding আগের মতোই কাজ করে, onResume-এ অবস্থা হালনাগাদ হয়। "Keyboard Settings" card tap করলে Layouts card-এ scroll হয়। "Try typing here..." field card (pencil icon + send-style button — button field clear করে, মরা UI নয়) + ছোট নির্দেশনা। Layouts card: অ Avro / ন Jatiyo / প Probhat / globe English row, iOS toggle, ≥1 layout guard আগের মতোই (toast দিয়ে আটকায়), একই card-এ Theme row (palette icon)। Number row আলাদা card-এ। Learned words card: bulb icon, subtitle-এ count, tap-এ expand হয়ে ব্যাখ্যা + Clear button। Advanced আর About & Credits expandable card-এ — সব setting/credit আগের মতোই পৌঁছানো যায়, কিছু হারায়নি (Advanced/About default বন্ধ, tap-এ খোলে; Layouts default খোলা, header tap-এ বন্ধ করা যায়)। নিচে হালকা নীল wave + ডানদিকে সরলীকৃত জাতীয় স্মৃতি সৌধ silhouette (নিজে আঁকা triangular fin, card-এর পেছনে, scroll/tap আটকায় না)। Launcher icon-ও নীল tile + সাদা keyboard + মানচিত্র silhouette (adaptive foreground + পুরনো Android-এর vector, দুটোই)।
- Mockup থেকে পার্থক্য (সৎ): subtitle ও Layouts-এ Probhat রাখা হয়েছে; mockup-এর উপরের back arrow / ⋮ menu নেই (এটা app-এর home, back যাওয়ার জায়গা নেই; menu-তে দেওয়ার মতো কিছু নেই — মরা button দেওয়া হয়নি); status card-এ chevron নেই; try-field-এর নিচে ছোট নির্দেশনা লাইন আছে; number row/Advanced/About card mockup-এ নেই কিন্তু নিচে আছে; মানচিত্র silhouette approximate, সৌধ সরলীকৃত — হুবহু ছবি নয়। 320dp width-এ layout math: header icon 76dp + title জায়গা ~198dp ("UDC Keyboard" 26sp-তে ধরে), layout row-তে label জায়গা ~160dp — লম্বা label wrap হবে, overflow নয়। Screenshot যাচাই local-এ সম্ভব নয় — owner device test-ই শেষ কথা।
- Actions: emoji commit 3678916 run 51992244126 — success; UI redesign commit 70333ce run 51992613499 — success। চূড়ান্ত APK (দুটোই একসঙ্গে, v0.5.0) 1272007 bytes, sha256 6623c5d3a58a5cc50a711c9af4a464af1d3b05ae0cfbe7bafc50cb85b5906074।

## v0.6.0 — keyboard redesign (owner mockup) + voice + theme/height, 2026-12-27

Owner mockup (local only, `replica/screens/reference-keyboard-design.png`, push হয়নি): "কিবোর্ডের ডিজাইন এমন হবে!" — সঙ্গে correction: "ম্যাপিং লাগবে না স্যার" — অভ্র key-তে Latin letter-এর নিচে বাংলা sub-label mapping **নেই** (mockup-এর sub-label ভুলও ছিল)। Latin letter একাই, corner hint (long-press number/symbol) আগের মতো ছোট। জাতীয়/প্রভাত shift variant আগের মতো corner hint-এই, নতুন sub-label কোথাও নেই।

- Keyboard redesign (light): lavender gradient background (#E9EDFA→#DCE3F5), সাদা key, বড় corner radius (14dp), নরম shadow, 6dp gap + 8dp side padding। Function key (shift/backspace/123/globe) হালকা blue-grey #C9D2EA, enter key নীল #0B63E5 সাদা return arrow। Dark-navy-তে একই shape/radius dark palette-এ, enter নীলই থাকে।
- Top strip তিন pill: বাঁয়ে "অ | En" (active দিক accent highlight; অ tap = শেষ ব্যবহৃত বাংলা layout, En tap = English; enabled layout মেনে, বন্ধ থাকলে English toast), মাঝে suggestion candidate (thin divider, tap commit; idle অবস্থায় clipboard + quick-edit + settings icon মাঝের pill-এই, তাই সব reachable), ডানে emoji ☺ + mic (নিজে আঁকা monochrome icon)। Composing অবস্থায়ও বাঁ/ডান pill থাকে।
- Bottom row: "123" (symbol layer, ?123 নয়), globe (layout cycle, spacebar swipe-এর মতোই), comma, চওড়া spacebar (ছোট নীল keyboard icon + layout নাম অভ্র/জাতীয়/প্রভাত/English — mockup-এ "UDC Keyboard" ছিল, কোন layout চলছে বোঝার জন্য নাম রাখা হয়েছে), বাংলা layout-এ দাঁড়ি / English-এ period, নীল enter। Shift/backspace outline icon নিজে আঁকা; one-shot/caps-lock অবস্থা আগের মতোই স্পষ্ট (accent highlight / ভরা accent + সাদা icon + underline)।
- সব আগের আচরণ অক্ষত: spacebar swipe, space-cursor, long-press x/c/v সব-লেখা, key popup, number row option (একই style), clipboard/quick-edit/emoji panel নতুন রঙে (lavender bg, সাদা rounded card/pill)।
- Layout math simulation: সব row (10/9/shift/bottom/Probhat 12/symbol) 320/360/393/412/800/1280dp width-এ দুই পাশে সমান 8dp padding-এ fit, cut-off নেই। 320dp-এ centre pill 92dp — idle icon তিনটা pill-এর ভেতরে সঙ্কুচিত হয়, candidate লেখা প্রয়োজনে "…" দিয়ে ছোট হয়।
- Voice input (আসল): top pill-এর mic → Android SpeechRecognizer, Advanced-এ বেছে নেওয়া engine (এখন component package/class সংরক্ষিত হয়, আগে শুধু label ছিল; পুরনো label মান থাকলে system default ধরা হয়)। ভাষা: বাংলা layout-এ bn-BD, English-এ en-US। RECORD_AUDIO runtime permission — IME থেকে সরাসরি চাওয়া যায় না বলে app খুলে চাওয়া হয় (toast সহ)। Listening অবস্থা centre pill-এ "Listening..." + pulsing mic, partial result দেখায়, final result commit + space। Error (permission নেই, recognizer নেই, engine-এর internet লাগে, no match ইত্যাদি) English message centre pill-এ, crash নয়। সৎ সীমা: recognition phone-এর speech engine করে, engine অনুযায়ী online হতে পারে (যেমন Google-এরটা); app-এর নিজের internet permission নেই। Settings থেকে "voice আসছে" stub লেখা বাদ।
- Theme picker (app-এর Keyboard card-এ): Light lavender (default), Dark navy, Blue accent, Green accent — accent variant-এ enter/active রঙ বদলে, বাকি light base একই। পুরনো dark-theme toggle-এর মান migrate হয়। Layouts card থেকে theme toggle সরেছে (picker-এ গেছে)।
- Keyboard height: app-এ slider 85%–120% (default 100%), key row height-এ প্রয়োগ হয়, panel/emoji panel-এর height-ও একই মাপে (লাফ নেই), সংরক্ষিত থাকে। Portrait/landscape আলাদা height এখনো নয় — একটাই slider।
- versionCode 9, versionName 0.6.0।
- Device test: owner-এর ফোনে বাকি (design মিল, voice বাংলা/English, permission flow, theme, height)।
- Actions run 51993263350 — success (commit ebf85c1)। APK 1285359 bytes, sha256 b671e7973391255c9082ac1de4fb98001458a1f7647c1cac7dccb1e25ca74e25।

## v0.6.1 — UX audit + fix (owner "/UX fix"), 2026-12-27

Screenshot ছাড়া code + layout math থেকে audit। প্রতিটি finding code-এ যাচাই করে fix; subjective সিদ্ধান্ত Group B-তে আলাদা (নিচে), implement হয়নি।

Group A (fix হয়েছে):
- Tap target: top pill 46→48dp (portrait strip 58dp, landscape 50dp); narrow screen-এ অ/En ও emoji/mic pill সঙ্কুচিত হয়ে centre pill বড় হয় (320dp-এ centre 92→106dp)। Candidate cell কমপক্ষে ~54dp — সংখ্যা width অনুযায়ী (320dp-এ 1, 393dp-এ 3, বড় screen-এ 5; আগে 320dp-এ 5টা candidate প্রতিটা ~18dp ছিল), লেখা আগে ছোট হয় (17→12.5sp) তারপর "…"। Emoji cell ~48dp+ (column 320dp-এ 8→6), category tab 32→48dp scrollable, tab bar 44→48dp, ABC/backspace target 88→96dp। Clipboard header 42→48dp, row 46→52dp, delete 44→48dp। Enter key weight 1.3→1.5 (spacebar 4.2→4.0)। Height 85%-এ key floor: portrait 44dp, landscape 38dp (আগে landscape 34dp)।
- Pressed feedback: pill/icon/candidate/panel button/emoji-তে চাপের highlight (আগে শুধু key-তে ছিল)। Strip icon long-press-এ tooltip label centre pill-এ (Clipboard/Quick edit/Settings/Emoji/Voice typing/Bangla/English layout)।
- Accidental tap: finger যেখানে নেমেছে সেখানেই tap গণনা হয় — key থেকে slide করে strip-এ ছাড়লে আর strip trigger হয় না (উল্টোটাও)। Key ছাড়ার জায়গা key-র বাইরে (8dp slop-এর বেশি) হলে cancel। 28dp-এর বেশি slide করলে long-press/backspace repeat থামে।
- Contrast (হিসাব করা): active অ/En pill আগে accent লেখা translucent highlight-এ 3.18–3.71:1 (সব theme fail) — এখন ভরা enter-রঙ pill-এ সাদা লেখা: Light/Dark 5.34:1, Blue 6.24:1, Green 5.42:1। Dark accent #4D94FF→#6FA8FF: key-র উপর 4.16→5.18:1, pill-এ 6.18:1; caps-lock key accent-এর বদলে enter-রঙ (সাদা icon 5.34:1)। App test-field hint #7A8AA5 (3.50:1) → #5A6B84 (5.42:1)। বাকি মূল জোড়া আগেই AA: text/key 17.26 (light) ও 12.48 (dark), secondary/pill 5.30/7.32, accent/pill 4.87–5.68।
- State visibility: settings-এ বন্ধ layout-এর pill দিক dim; enter key-তে editor action-এর নাম (Search/Send/Go/Next/Done বা app-এর নিজের label) generic arrow-র বদলে; theme row-তে selected tint + check দুটোই সরে; onboarding step 1 হয়ে গেলে "Done" লেখা, button লুকানো।
- Field ধরন: password field-এ English প্রথমে, composing/suggestion/voice/clipboard panel বন্ধ (আগে phonetic composing ও suggestion password field-এও চলত); number/phone/date field symbol layer-এ খোলে। Emoji panel যেখান থেকে খোলা (symbol layer সহ) সেখানেই ফেরে (আগে symbol থেকে খুললে letter layout-এ ফিরত)।
- Destructive confirm: clipboard Clear দুই- tap ("Sure?"), learned words Clear-এ confirmation dialog (আগে এক tap-এই মুছত, undo নেই)।
- Voice message: লেখা আগে ছোট হয় (15→11sp) তারপর কাটে, বার্তা ছোট করা, দেখানোর সময় 3→4.5s।
- Settings app: toggle row পুরোটাই tappable (আগে শুধু 52×32 switch), row 56dp, switch touch area 56×48 (track আঁকা 52×32); header row 56dp, chevron 36×48; action button 52dp; test-field clear 48×48; theme row 56dp; spinner 48dp; height slider-এ live preview bar (percent-এর সঙ্গে key-row bar বড়/ছোট হয়) + slider 48dp। "Keyboard Settings" card-এর subtitle সৎ করা (আসলে নিচে scroll করে)। Corner hint 10→11sp। Keyboard view-তে contentDescription (layout নাম)।
- Residual (সৎ): 320dp-এ centre-pill icon ~35dp ও letter key ~25dp চওড়া — 10-key row ও তিন pill একসঙ্গে রাখলে এর বেশি জায়গা নেই; Group B-তে বিকল্প।

Group B (owner সিদ্ধান্ত, implement হয়নি):
1. Candidate সংখ্যা বনাম cell আকার: এখন বড় cell, কম candidate (393dp-এ 3)। বিকল্প: ছোট cell-এ 5টা, বা centre pill লম্বা করে অ/En ছোট। সুপারিশ: বর্তমানটাই রেখে device-এ দেখা।
2. Globe key এক tap-এ layout বদলায় — accidental switch-এর ঝুঁকি; বিকল্প long-press বা বাদ (spacebar swipe + অ/En আছেই)। সুপারিশ: রেখে দেওয়া, mockup-এ ছিল।
3. অ tap শেষ বাংলা layout-এ যায়, জাতীয়/প্রভাত আলাদা করে বাছার উপায় pill-এ নেই (spacebar swipe/globe দিয়ে ঘুরতে হয়)। বিকল্প: অ long-press-এ বাংলা layout তালিকা। সুপারিশ: long-press তালিকা যোগ করা।
4. Landscape-এ keyboard এখনো screen-এর বড় অংশ নেয়; আলাদা landscape height setting। সুপারিশ: পরে।
5. বড় system font scale-এ key label sp অনুযায়ী বাড়ে; cap করা accessibility বনাম fit-এর সিদ্ধান্ত। সুপারিশ: cap না করা।
6. Custom-drawn keyboard-এ TalkBack-এর জন্য প্রতি-key accessibility node নেই (শুধু পুরো view-র description)। বড় কাজ, আলাদা phase।
7. Quick-edit panel কাজের পর খোলা থাকে (arrow বারবার চাপার জন্য), clipboard paste-এ বন্ধ হয় — এই অসামঞ্জস্য ইচ্ছাকৃত; বদলাতে চাইলে owner বলবেন।

- versionCode 10, versionName 0.6.1।
- Device test: owner-এর ফোনে বাকি।
- Symbol page 2 (owner addition, একই v0.6.1 build-এ): 123 layer-এর চওড়া `=\<` key এখন page 2 খোলে (= আর \ page 2-তে আছে); page 2-র চওড়া `?123` key page 1-এ ফেরায়, ABC letter layout-এ। Page 1-এর arrangement owner-এর মতোই, শুধু দুটো hint বদল: `-` long-press এখন – (en-dash; _ page 2-তে), আর period/দাঁড়ি long-press-এ … (comma-র … hint আগেও ছিল কিন্তু code-এ fire হতো না — fix)। Page 2 নিজের সাজানো, একই 10/10/7+backspace আকার ও bottom row, lavender/white/blue-enter design: সারি 1 `~ ` | { } [ ] \ < >`, সারি 2 `£ € ¥ $ ¢ % ^ _ = °`, সারি 3 `?123 √ π ÷ × ± ∞ ≠ ⌫`। Long-press-এ (corner hint-এ দেখা যায়): ≈ ´ ¦ • · † ‡ § ≤ ≥ / ® © ™ ¤ ₩ ‰ ↑ – ≡ ℃ / ∛ Π ¶ → ∓ ← ↓। Layout math 320–1280dp fit যাচাই (page 1-এর একই weight)।
- Actions: প্রথম run 51994465711 fail (dark accent লাইনে comment comma গিলে ফেলেছিল — নিজের ভুল, fix commit 77af040), run 51994713097 success (UX fix), run 51994913256 success (symbol page 2 সহ চূড়ান্ত, commit 1aaeae3)। APK 1292011 bytes, sha256 2aeb99456546d149fa4ae71adc020f7d2f40239b30909710e21e4da98affb46e।

## v0.6.2 — long-press variant popup (owner request), 2026-12-27

Owner video + কথা: "লং প্রেস করে ধরে রাখলে সিম্বল এভাবে বসছে। রিদ্মিক এর টার মত করো।" — আগে long-press করলেই corner symbol সঙ্গে সঙ্গে বসে যেত, বেছে নেওয়ার উপায় ছিল না। এখন আচরণটা reference-এর মতো, কিন্তু design/code/data সব নিজের (lavender/white/blue, dark theme-এও একই card; variant তালিকা generic Unicode — accented letter, currency/math/punctuation variant, সম্পর্কিত বাংলা অক্ষর — কোনো proprietary data file নয়)।

- Long-press (Advanced-এর delay setting অনুযায়ী) করলে key-র উপরে variant popup খোলে (grid, দরকারে wrap, ধারের key-তে screen-এর ভেতরে clamp, top row-তে strip-এর উপরেও উঠতে পারে — সবার উপরে আঁকা হয়)। Cell ~48dp, কখনো ~44dp-এর নিচে নয় (column সংখ্যা width অনুযায়ী কমে; layout math simulation 320–1280dp যাচাই)। Highlight করা cell enter-রঙে ভরা, সাদা লেখা।
- **Default highlight = আগের corner-hint symbol** — slide না করে ছাড়লে ঠিক আগের symbol-ই বসে। ধরে রাখা অবস্থায় কিছুই বসে না। আঙুল slide করলে highlight সরে (popup-এর বাইরে গেলেও সবচেয়ে কাছের cell highlight থাকে, ছাড়লে সেটাই বসে — slide-away cancel নেই, কারণ default-টা আগের symbol-ই)। Touch-down-এর চারপাশে 10dp dead zone, যাতে top row-তে popup key-র উপর উঠলেও default হঠাৎ না বদলায়। Popup খুললে ও highlight বদলালে haptic (vibration setting মেনে)।
- Variant set: অভ্র/English অক্ষরে corner symbol প্রথমে, তারপর accented রূপ (a: @ à á â ä æ ã å ā; e/i/o/u একই ধাঁচে; n: অভ্রতে ঃ / English-এ : default, তারপর ñ ń ň; s ś š ş ß; z ź ż ž ইত্যাদি; shift on থাকলে accented রূপ বড় হাতের)। অঙ্কে (number row + দুই symbol page) অন্য script-এর অঙ্ক default, তারপর superscript/fraction (১: 1 ¹ ½; ০: 0 ⁰ °)। Symbol key-তে: $: ¤ € £ ¥ ₹ ৳, % ‰, & §, * ★ ☆, - – — _, + ±, ( < [ {, ) > ] }, ! ¡, " “ ” « », ' ‘ ’, : ৎ (default, হারায়নি) ঃ, ; ঞ (default) ং, / \, ? ¿, . … ·, , … ‚, ৳ $ ₹, @ © ®, # ♯, = ≡ ≠ ≈, ~ ≈ ˜, | ¦, ^ ↑ ˆ, ° ℃, √ ∛, π Π, ÷ ¶ ×, ইত্যাদি। জাতীয়/প্রভাত key-তে shift variant default, তারপর সম্পর্কিত অক্ষর/চিহ্ন (ক: খ গ ঘ; া: অ আ; ্: । ঁ ং ঃ; shift on থাকলে shifted অক্ষরের সম্পর্কিত রূপ)।
- ব্যতিক্রম অপরিবর্তিত: x/c/v long-press Cut/Copy/Paste (all) label popup সহ, backspace repeat, spacebar swipe/cursor, shift, globe/123/ABC/enter। Comma/period-এ variant popup আছে। Tap popup আগের মতোই, long-press popup সেটাকে বদলে দেয়। Emoji skin-tone bar-এর card style variant popup-এর সঙ্গে এক করা হয়েছে।
- Composing: variant commit-এর আগে phonetic শব্দ commit হয় (service-এর onChar আগের মতোই); accented Latin অক্ষর Latin হিসেবেই বসে, phonetic হিসেবে নয়।
- versionCode 11, versionName 0.6.2।
- Device test: owner-এর ফোনে বাকি।
- Actions run 51996280605 — প্রথম attempt fail (Maven Central 429 Too Many Requests, dependency resolve হয়নি — code-এর ভুল নয়), rerun (attempt 2) success (commit 735e677)। APK 1299403 bytes, sha256 8dbdcccaa05aba74af0ae587c29a186575c923afd565fde880faa7cde5e8a78b।

## v0.6.3 — dedicated number pad (owner request), 2026-12-27

Owner অন্য keyboard-এর number pad-এর video দেখে: "alada dedicated number pad rakha jayna" — clean-room behaviour, design/code/arrangement নিজের (lavender/white/blue enter, dark theme-এও একই)।

- Entry point দুটো: (1) top strip centre pill-এ idle অবস্থায় **123 icon** (number pad / clipboard / quick-edit / settings — চার icon; long-press-এ "Number pad" label; pad খোলা থাকলে icon accent রঙে, আবার tap করলে বন্ধ হয়ে আগের layout-এ ফেরে)। Centre pill-এ জায়গা করতে অ/En pill 104→96dp; icon target 412dp+ width-এ 48dp, 393dp-এ ~43dp, 320dp-এ ~27dp (তিন pill + চার icon-এ এর বেশি জায়গা নেই — সৎ residual)। (2) **123 key long-press** (tap আগের মতো symbol layer)।
- Pad layout (নিজের সাজানো, বড় key): সারি ১ `+ ১ ২ ৩ ⌫`, সারি ২ `− ৪ ৫ ৬ %`, সারি ৩ `× ৭ ৮ ৯ =`, সারি ৪ `÷ ABC ১২৩ . ০ space enter` (English-এ অঙ্ক 1-0, script key-তে ১২৩)। Operator display − × ÷ কিন্তু insert হয় ASCII `- * /` (calculator/amount field যাতে নেয়); glyph long-press-এ (×→·, ÷→∶, −→–, +→±)। % long-press ‰, . long-press comma (তারপর :), = long-press ≠ ≈ ≤ ≥ ( ), অঙ্ক long-press অন্য script। Backspace repeat, popup preview, pressed feedback, haptics আগের setting অনুযায়ী।
- মোট height আগের layout-এর সমানই (height slider সহ; number row on থাকলে pad-এর ৪ সারি সেই বাড়তি জায়গায় ছড়িয়ে key আরো বড় হয় — portrait-এ key height 52dp, number row সহ 66.5dp)। Top strip আগের মতোই থাকে। Layout math simulation 320–1280dp: digit key 320dp-এ 58dp চওড়া, bottom row 393dp-এ 40–54dp, 320dp-এ 32–42dp (সাত key-র সারি, height 52dp)।
- Digit script: pad খোলার সময় layout অনুযায়ী (বাংলা layout-এ ১-০, English-এ 1-0), script key-র label অন্য script দেখায়, toggle ওই pad session জুড়ে থাকে (emoji/clipboard ঘুরে এলেও)। Composing শব্দ pad খোলার আগে commit হয়; pad input সরাসরি commit, suggestion নেই।
- ABC pad যেখান থেকে খোলা সেখানেই ফেরায় (symbol layer থেকে খুললে symbol-এই)। Emoji panel pad থেকে খুললে pad-এই ফেরে (আগে physical-Alt toggle emoji থেকে letter layout-এ ফিরত — সেটাও ঠিক করা হয়েছে, এখন যেখান থেকে খোলা সেখানেই ফেরে); clipboard/quick-edit panel pad-এর উপর খোলে, বন্ধে pad-ই থাকে।
- Field ধরন: **pure number field সরাসরি pad-এ খোলে, Latin অঙ্ক প্রথমে** (amount/calculator field বাংলা অঙ্ক নাও নিতে পারে; ১২৩ key দিয়ে বদলানো যায়)। Phone/date field আগের মতো symbol layer-এ (+ * # লাগে)। Password field-এ pad চলবে (শুধু অঙ্ক, English base বলে Latin script)।
- versionCode 12, versionName 0.6.3।
- Device test: owner-এর ফোনে বাকি।
- Actions run 52102772429 — success (commit 9f18d31)। APK 1301827 bytes, sha256 4d0cb97454434d4d3dc52391afa99c4bb264f13ab0fe2bd5c4daf272d28b35c1।

## v0.6.4 — number-pad UX polish (owner screenshot "Ux emon kno?"), 2026-12-27

Owner device screenshot-এ pad-এর defect: বাংলা অঙ্ক পাতলা/ছোট (৪ দেখতে 8, ০ ছোট o), প্রতি digit key-তে corner Latin hint-এর ভিড়, bottom row চাপা (space সরু, গায়ে "অভ্র" লেখা; 0 সরু; enter arrow বড়), strip icon মিশ্র style (নীল 123, ✎/⚙ glyph — gear দেখতে সূর্যের মতো), app header title status bar-এর নিচে কাটা, key-র ফাঁক বেশি। Owner correction তিনটা: (1) "8 er nice 0 thakbe number pad e . lagbe na r Keybord layout dekhan lgbena" — ০ ৮-এর নিচে, decimal key নেই, pad-এ layout দেখানো যাবে না; (2) "number pad e space e thakbe na" — space key-ও নেই; (3) "দুটোই বাদ দাও" — pad-এ অ|En switcher-ও নেই, ১২৩/123 digit-script toggle-ও নেই (letter layout-এ অ|En আগের মতোই)।

- Pad final grid: সারি ১ `+ ১ ২ ৩ ⌫`, সারি ২ `− ৪ ৫ ৬ %`, সারি ৩ `× ৭ ৮ ৯ =`, সারি ৪ `÷ ABC ০ enter` (÷ 0.85, ABC 0.95, ০ 1.9, enter 2.2 weight; 393dp-এ ০ 117dp চওড়া, centre ৮-এর centre থেকে ~5dp পাশে; enter 135dp নীল)। Decimal key নেই, space key নেই, script toggle নেই — digit script entry অনুযায়ী fixed (বাংলা layout→বাংলা অঙ্ক, English/number field→Latin; অন্য script অঙ্ক long-press-এ, comma ০ long-press-এ)।
- Pad glyph: digit/operator 20→30sp bold, centred; corner hint pad-এ আঁকা হয় না (hint data long-press popup-এর default হিসেবে থাকে, variant আগের মতোই কাজ করে)। Backspace icon ছোট/পরিষ্কার outline, enter arrow স্বাভাবিক মাপে। Pad gap 6→5dp, radius letter keyboard-এর মতোই 14dp, মোট height অপরিবর্তিত।
- Strip icon এক সেট: সব নিজে আঁকা outline, ~22dp optical box, 1.9dp stroke, একই রঙ, accent শুধু active অবস্থায় — 123 এখন outlined key tile-এর ভেতরে, clipboard, pencil (quick-edit), আসল gear (দাঁত + centre hole), emoji face, mic outline capsule। Letter layout-সহ সব জায়গায় একই সেট। Pad খোলা থাকলে অ|En pill লুকানো ও disabled, centre pill ওই জায়গা নেয়; strip icon থাকে।
- App: window inset অনুযায়ী body-র top/bottom padding — header title/icon status bar-এর নিচে কাটবে না।
- আচরণ অপরিবর্তিত: entry point দুটো, ASCII operator, long-press variant, ABC return, field নিয়ম, theme, height slider।
- Layout math simulation 320–1280dp: digit key 393dp-এ 77dp, bottom row ÷43/ABC48/০117/enter135dp; 320dp-এ digit 61dp, ০ 93dp।
- versionCode 13, versionName 0.6.4।
- Device test: owner-এর ফোনে বাকি।
- Actions: run 52108453710 success (polish), run 52108667028 fail (PAD_SCRIPT সরাতে গিয়ে label-size when branch ভেঙেছিল — নিজের ভুল, fix commit d80c13c), run 52108818344 success (চূড়ান্ত)। APK 1303163 bytes, sha256 69d1826626c9d27368a2919588b74deb9446efa9c9340f4d9b8337df954e6873।

## v0.6.5 — 8 new themes + main-view redesign + gear tools panel + icon set, 2026-12-27

Owner preview থেকে নতুন ৮টা theme-ই অনুমোদন ("নতুন ৮টাই add করো"), তারপর একই build-এ: "keyboard er main view improve koro. suggested view nai... key er size arektu kore boro koro", "অ আর en button er kse settings button rkho. otar moddhei sob niye jao", "icon gulo aro improve koro"। (Owner "UI UX Pro Max" বলেছিলেন — ওই নামে কোনো skill install নেই, professional UX নীতি সরাসরি প্রয়োগ করা হয়েছে, skill-এর দাবি করা হয়নি।)

- Theme মোট 12টা: আগের Light Lavender (default), Dark Navy, Blue Accent, Green Accent + Sunset, Rose, Mint, Sand, AMOLED Black, Midnight Purple, Ocean Dark, Neon Dark (preview-র bg/key/text/function/enter রঙ)। বাকি field (pill, pressed, secondary, suggestion surface) light/dark অনুযায়ী derive করা। Contrast যাচাই (script): key text 10.55–17.40:1, function text 7.37–16.02:1, white-on-enter 4.56–5.70:1, accent-on-pill 4.57–7.65:1 — সব ≥4.5। যেখানে preview accent-এ white 4.5-এর নিচে ছিল সেখানে enter/accent সামান্য গাঢ়: Sunset #E85D04→enter #C24E02/accent #A84302, Mint #0CA678→#0B8563/#087355, Ocean enter #06A6C9→#0780A0, Neon enter #22C55E→#15803D; Rose accent #C2255C, Sand accent #8A5F28; dark theme-এ accent হালকা (AMOLED #6FA8FF, Midnight #B197FC), enter গাঢ়ই।
- Settings theme picker: দুই column grid, প্রতি cell mini preview (theme bg + key/function/enter chip + English নাম + selected check ও accent border), tap = apply + persist।
- Main view: strip এখন [অ|En] [⚙ gear] [suggestion view — সবচেয়ে চওড়া] [emoji] [mic]। Suggestion view সবসময় দেখা যায়: composing-এ candidate (প্রথমটা accent chip-এ সাদা bold), idle-তে tappable starter word (বাংলা: আমি/আপনি/কি/না/হবে; English: I/you/the/and/thanks), শব্দের পর next-word আগের মতোই। Tap = commit + space। Password field-এ শব্দ নেই ("Suggestions off" লেখা, security নিয়ম অপরিবর্তিত)। Number pad-এ suggestion জায়গায় "Number pad" label (layout/শব্দ নয়, owner-এর আগের নিয়ম)।
- Gear panel ("সব ওটার মধ্যেই"): gear tap = Tools panel — Number pad (pad খোলা থাকলে "Close pad", active border), Clipboard, Quick edit, Themes (12টা mini preview, tap-এ সঙ্গে সঙ্গে theme বদলায় + persist), Keyboard height stepper (−/%/+ , 85–120%, panel খোলা রেখেই বদলায়), Settings (app খোলে)। Header-এ ✕ close; item বাছলে panel বন্ধ (height stepper ছাড়া)। Strip থেকে আলাদা 123/clipboard/quick-edit/settings icon বাদ। Number pad 123 key long-press-এও আগের মতো খোলে।
- Key বড়: portrait key height 52→56dp (+7.7%), landscape 42→46dp, label 20→22sp, gap 6→5dp; height slider আগের মতো উপরে কাজ করে। মোট height 393dp portrait-এ ~300→~310dp (strip 58 + 4 সারি)। Suggestion cell 393dp-এ 3টা (~55dp করে), 320dp-এ 2টা, বড় screen-এ 5টা — layout math 320–1280dp।
- Icon set redrawn এক outline ধাঁচে: সব 1.9dp stroke (enter arrow 2.0), ~22–24dp optical box, rounded cap/join, theme-aware রঙ, active-এ accent, pressed feedback আগের মতো। Gear এখন আসল toothed polygon (8 দাঁত + centre hole, আগের line-teeth সূর্যের মতো লাগত), globe latitude chord circle-এর ভেতরে clip, spacebar keyboard glyph filled-এর বদলে outline, panel/emoji close ও backspace glyph (✕/⌫ text) বাদ দিয়ে আঁকা icon, নতুন check + height (double-arrow) icon। তালিকা: gear, emoji face, mic, globe, shift, backspace, enter arrow, clipboard, pencil, number-pad 123, check, close, height, keyboard glyph — কোনো ⚙☺✎ glyph font নেই (emoji panel-এর emoji content ছাড়া)।
- versionCode 14, versionName 0.6.5।
- Device test: owner-এর ফোনে বাকি।
- Actions: run 52137111506 success (themes), run 52137467090 success (suggestion bar + বড় key), run 52137591256 success (gear panel + icon, চূড়ান্ত commit d569bce)। APK 1312987 bytes, sha256 e8cf7d09d3f667f06a8dd2a35ca482b790f7c40c9a66e134dc21244b8a7131cc। Reference/preview repo-তে নেই, secret নেই।

## v0.6.6 — strip simplification, tighter gaps, cursor fix, layout defaults, 2026-12-27

Owner: "মেইন কীবোর্ডেটা। আর অ।en এই বাটনের কোনো দরকার আছে? স্পেস বাটনে সোয়াইপ করেই তো চেঞ্জ করা যায়। আর দুই কি এর মধ্যে ফাকা জায়গা আরো কমাও। আরেকটা বাগ রানিং লেখার মধ্যে কার্সর সরিয়ে নিয়ে গেলে কার্সর ঘুরে আগের জায়গায় যায় এটা ফিক্স করো।" পরে নিশ্চিত: strip-এ বাঁয়ে শুধু settings (gear) icon, মাঝে suggestion view, ডানে emoji + voice (mic) — আর কিছু নয়। আর fresh install-এ default layout শুধু English + অভ্র।

- **অ|En pill বাদ**: strip এখন [⚙ gear] [suggestion view — আরো চওড়া] [emoji] [mic]। Layout বদল spacebar swipe / globe দিয়েই; spacebar-এ layout নাম আগের মতো। হারানো যাতে কিছু না হয়, gear Tools panel-এ **Layouts row** (Avro/Jatiyo/Probhat/English chip, active-টা accent, বন্ধটা dimmed; dimmed chip tap করলে layout enable হয়ে সেটাতেই switch হয়)।
- **Key gap কম**: gap 5→3dp, side pad 8→5dp — key চওড়া/লম্বা দুটোই বেড়েছে, মোট height সামান্য কমেছে। Layout math 320–1280dp: key width 320dp-এ 28.3dp, 393dp-এ 35.6dp; suggestion view 393dp-এ 237dp চওড়া, এখন 4টা candidate cell (আগে 3টা), 320dp-এ 3টা। Pressed feedback আগের মতোই।
- **Cursor bug — কারণ ও fix**: phonetic শব্দ composing থাকা অবস্থায় editor পুরনো cursor জায়গায় composing region ধরে রাখে। User লেখার অন্য জায়গায় tap করে cursor সরালে আমাদের buffer-এ শব্দটা রয়ে যেত, ফলে পরের অক্ষরে `setComposingText` পুরনো region-এ লিখে cursor সেখানেই ফিরিয়ে নিত। Fix: `onUpdateSelection`-এ external cursor move ধরা হয় (selection composing region-এর শেষে ঠিকঠাক না থাকলে; region report না করা editor-এ range selection / পেছনে move / composing দৈর্ঘ্যের চেয়ে বড় jump) — তখন composing শব্দ ওই জায়গাতেই finish করে buffer clear, কখনো `setSelection` দিয়ে পুরনো জায়গায় ফেরানো হয় না; পরের অক্ষর নতুন cursor জায়গা থেকে composing শুরু করে। `onStartInputView`-তেও buffer clear-এর আগে composing span finish করা হয়। Selection-sequence simulation 11/11 pass (typing-এ abandon হয় না, আগে/পরে/মাঝে tap ও range select-এ হয়)। Device test বাকি — owner-এর ফোনে যাচাই ছাড়া "fixed" দাবি নয়।
- **Layout default**: fresh install-এ শুধু অভ্র + English on; জাতীয়/প্রভাত off, settings বা gear panel থেকে enable করা যায়। Existing install-এর saved choice অপরিবর্তিত — আগে কোনো preference save থাকলে আর জাতীয় কখনো explicitly set না হলে পুরনো default-on লিখে রাখা হয় (migration), যাতে upgrade-এ চুপচাপ বন্ধ না হয়ে যায়। Swipe/globe শুধু enabled layout-ই cycle করে।
- versionCode 15, versionName 0.6.6।
- Actions: run 52138859914 success (strip/gap/cursor), run 52139137960 success (layout default সহ চূড়ান্ত, commit b22d151)। APK 1313095 bytes, sha256 3c615be8afdc5379bd271ec78783f8ae271458dbfd8d76c2e42a46e572fb2e96। Reference repo-তে নেই, secret নেই।
