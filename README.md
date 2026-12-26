# UDC Keyboard

A Bangla Android keyboard (IME) — phonetic typing (Roman to Bangla), Jatiyo and Probhat fixed layouts, English, suggestions, emoji, voice typing, clipboard, themes and settings. Full parity is the goal, built in phases.

Built with original code and design. The phonetic engine uses the open-source **Ridmik Parser** (BSD-3-Clause, Copyright (c) 2012 Shamim Hasnath) under its licence — see `THIRD_PARTY_NOTICES.md`. No proprietary code, assets, logos or dictionary data from any other keyboard app are used.

## Status

v0.5.0: onboarding and settings (including Advanced: key popup, vibration, sound, long-press and space-cursor delays, show typed word, voice engine choice; optional number row), Avro phonetic with suggestion strip (learned words + 25,000-word Bangla dictionary and next-word suggestions, CC BY 4.0 — see `THIRD_PARTY_NOTICES.md`), Jatiyo (National, BDS 1738), Probhat and English layouts with a layout picker, spacebar swipe to cycle enabled layouts, spacebar hold-drag cursor movement, shift one-shot / double-tap caps lock, clipboard panel (recent copies, pin/delete, stored only on the phone), quick-edit panel and long-press x/c/v for cut/copy/paste (all text when nothing is selected), key popup, symbol layer, full emoji panel (Recent plus nine categories, 1,527 emoji, skin-tone variants on long-press; no GIF panel and no emoji search yet), light theme by default with a dark-navy option, redesigned settings home (light blue gradient, rounded cards, iOS-style toggles). Planning documents live in `replica/`.

## Build

Compilation happens only on GitHub Actions (`.github/workflows/build.yml`) — never locally. The debug APK is available as an artifact of each Actions run.

## Principles

- Offline-first: typing data never leaves the phone, no account needed; the only permission is vibration for keypress feedback.
- No secrets or keystores in this repository.
- README and app UI are always in English; Bangla appears only as typed/suggestion content and layout names.
