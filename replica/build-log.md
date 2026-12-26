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
