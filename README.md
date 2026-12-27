# UDC Keyboard

A Bangla Android keyboard (IME) — phonetic typing (Roman to Bangla), Jatiyo and Probhat fixed layouts, English, suggestions, emoji, voice typing, clipboard, themes and settings. Full parity is the goal, built in phases.

Built with original code and design. The phonetic engine uses the open-source **Ridmik Parser** (BSD-3-Clause, Copyright (c) 2012 Shamim Hasnath) under its licence — see `THIRD_PARTY_NOTICES.md`. No proprietary code, assets, logos or dictionary data from any other keyboard app are used.

## Status

v0.6.3: dedicated number pad (strip 123 icon or long-press the 123 key; large digit grid with + − × ÷ column inserting ASCII operators, % and = keys, ১২৩/123 digit-script toggle following the layout, ABC returns to the layout it was opened from, pure number fields open it directly with Latin digits while phone/date fields keep the symbol layer) on top of v0.6.2: long-press variant popup (hold a key, slide to highlight a variant — accented letters, symbol/currency/math variants, related Bangla letters in Jatiyo/Probhat — release inserts it; the corner-hint symbol is the default highlight, so long-press + release without sliding inserts what it did before; x/c/v cut/copy/paste, backspace repeat and spacebar gestures unchanged) on top of v0.6.1: UX audit fixes (larger tap targets, pressed feedback and long-press tooltips in the top pills, contrast fixes in all themes, password/number field handling, destructive-action confirmations, settings rows fully tappable, height slider preview) on top of v0.6.0: onboarding and settings (including Advanced: key popup, vibration, sound, long-press and space-cursor delays, show typed word, voice engine choice; optional number row), Avro phonetic with suggestion strip (learned words + 25,000-word Bangla dictionary and next-word suggestions, CC BY 4.0 — see `THIRD_PARTY_NOTICES.md`), Jatiyo (National, BDS 1738), Probhat and English layouts with a layout picker, spacebar swipe to cycle enabled layouts, spacebar hold-drag cursor movement, shift one-shot / double-tap caps lock, clipboard panel (recent copies, pin/delete, stored only on the phone), quick-edit panel and long-press x/c/v for cut/copy/paste (all text when nothing is selected), key popup, symbol layer with a second extended-symbol page (=\< key), full emoji panel (Recent plus nine categories, 1,527 emoji, skin-tone variants on long-press; no GIF panel and no emoji search yet), lavender keyboard redesign with top pills (অ/En switch, suggestions, emoji + mic), voice typing via the phone's speech engine (Bangla in Bangla layouts, English in English; microphone permission asked on first use, recognition may be online depending on the engine — the app itself has no internet permission), theme picker (light default, dark navy, blue and green accents), keyboard height setting (85–120%), redesigned settings home (light blue gradient, rounded cards, iOS-style toggles). Planning documents live in `replica/`.

## Build

Compilation happens only on GitHub Actions (`.github/workflows/build.yml`) — never locally. The debug APK is available as an artifact of each Actions run.

## Principles

- Offline-first: typing data never leaves the phone through this app, no account needed; permissions are vibration for keypress feedback and microphone only while dictating (recognition is done by the phone's speech engine, which may work online).
- No secrets or keystores in this repository.
- README and app UI are always in English; Bangla appears only as typed/suggestion content and layout names.
