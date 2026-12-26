# UDC Keyboard

A Bangla Android keyboard (IME) — phonetic typing (Roman to Bangla), Jatiyo and Probhat fixed layouts, English, suggestions, emoji, voice typing, clipboard, themes and settings. Full parity is the goal, built in phases.

Built with original code and design. The phonetic engine uses the open-source **Ridmik Parser** (BSD-3-Clause, Copyright (c) 2012 Shamim Hasnath) under its licence — see `THIRD_PARTY_NOTICES.md`. No proprietary code, assets, logos or dictionary data from any other keyboard app are used.

## Status

v0.1.0 vertical slice: onboarding, phonetic (Avro-style) and English layouts, spacebar swipe to switch layouts, suggestion strip, symbol layer, simple emoji panel, light theme by default with a dark-navy option. Planning documents live in `replica/`.

## Build

Compilation happens only on GitHub Actions (`.github/workflows/build.yml`) — never locally. The debug APK is available as an artifact of each Actions run.

## Principles

- Offline-first: typing data never leaves the phone, no account needed, no permissions.
- No secrets or keystores in this repository.
- README and app UI are always in English; Bangla appears only as typed/suggestion content and layout names.
