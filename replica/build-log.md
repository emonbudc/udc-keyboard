# Build log — UDC Keyboard

Compile শুধু GitHub Actions-এ (owner নির্দেশ, local compile নয়)।

## v0.1.0 — vertical slice (phase 1), 2026-12-26

- Onboarding (S01): enable + default বেছে নেওয়া, test field, light/dark-navy theme toggle, BSD licence credit।
- IME: phonetic (অভ্র, Ridmik Parser BSD-3-Clause) + English, spacebar swipe-এ layout বদল, suggestion strip-এ বাংলা candidate, space/tap-এ commit।
- Symbol layer (?123), ছোট emoji grid, corner hint + long-press, backspace long-press repeat।
- Package `xyz.repdoc.udckeyboard`, compileSdk 34, minSdk 24, AGP 8.5.2, Kotlin 2.0.20, Gradle 8.9, JDK 17 (Actions)।
- কোনো permission নেই, internet নেই।
- Actions run: (push-এর পর হালনাগাদ হবে)
- Device test: owner-এর ফোনে বাকি — test ছাড়া "হয়েছে" নয়।
