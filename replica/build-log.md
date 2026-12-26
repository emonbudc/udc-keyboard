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
