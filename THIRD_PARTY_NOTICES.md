# Third-party notices

## Ridmik Parser

- Source: https://github.com/sha256/Ridmik-Parser
- Imported at commit: `257861803f6fba8a38eca2e198be7a2a0780d7ea` (2013-06-15)
- Location in this repo: `third_party/ridmik-parser/`
- Licence: BSD-3-Clause — full text in `third_party/ridmik-parser/LICENSE`
- Copyright (c) 2012, Shamim Hasnath

The phonetic (Roman → Bangla) conversion engine in UDC Keyboard is based on
Ridmik Parser, used under the BSD-3-Clause licence. The copyright notice,
licence conditions and disclaimer are retained as the licence requires.
Neither the name of the copyright holder nor the names of its contributors
are used to endorse or promote UDC Keyboard.

Any modifications made in this repo will be noted here.

## Bangla dictionary wordlist

- Source: https://codeberg.org/Helium314/aosp-dictionaries
  (`wordlists/main_bn.combined`, Bangla main wordlist, 147,962 entries;
  dictionary header: "Bangla dictionary by Md. Rifat Hasan Jihan")
- Upstream source lists: Leipzig Corpora Collection
  (https://wortschatz.uni-leipzig.de/en/download), proofread and corrected
  by the aosp-dictionaries contributors
  (see `wordlists/main_bn.source` in that repository)
- Licence: Creative Commons Attribution 4.0 International (CC BY 4.0) —
  https://creativecommons.org/licenses/by/4.0/
- Location in this repo: `app/src/main/assets/bangla_words.txt` and
  `app/src/main/assets/bangla_bigrams.txt`
- Changes made: extracted the 25,000 most frequent words (Bangla script
  only, at least two characters) as a plain frequency-ordered word list
  for the suggestion strip (v0.3.0), and the next-word (bigram) pairs
  for 7,543 of those words (up to four likely next words each, source
  order kept) as a plain pair list for next-word suggestions (v0.4.0).
  Licence re-verified 2026-12-27 against the repository README
  (Bangla main: next-word data yes, 147,962 words, "source lists under
  CC BY 4.0").

## Keyboard layout standards (factual key positions)

- Jatiyo: Bangladesh national standard BDS 1738 (Bangladesh Computer
  Council specification), as published in xkeyboard-config `symbols/bd`.
- Probhat: standard Probhat key positions as published in
  xkeyboard-config `bd(probhat)` / `in(ben_probhat)`.

## Google ML Kit on-device Translation

- Dependency: `com.google.mlkit:translate:17.0.3` (version verified
  against Google's ML Kit Android documentation, 2026-12-27)
- Used for: real-time Bangla ⇄ English translation in the keyboard
  (v0.7.0). The Bengali language pack (about 30 MB) is downloaded by
  ML Kit only when the user taps Download; translation then runs
  on-device.
- Terms: ML Kit Terms of Service
  (https://developers.google.com/ml-kit/terms), incorporating the
  Google APIs Terms of Service, and the ML Kit on-device translation
  usage guidelines
  (https://developers.google.com/ml-kit/language/translation/translation-terms),
  which require compliance with the Google Cloud Translation API
  attribution requirements as far as they apply to applications.
- Attribution: translations shown in the app are marked "by Google"
  in the preview, and the in-app Credits state that translations are
  powered by Google and that Google disclaims all warranties related
  to the translations, express or implied, including accuracy.
- Data: ML Kit processing of the input text happens on-device and
  ML Kit does not send that text or the translation to Google
  servers. ML Kit APIs may contact Google servers for bug fixes,
  updated models and hardware-accelerator information, and send
  metrics about API performance and utilisation, per the ML Kit
  Terms of Service. This is disclosed in the app (Settings →
  Advanced → Real-time translate, and Credits) and the README.
- No Google name, logo or brand feature is used in the app's name or
  icon, and no affiliation with or endorsement by Google is implied.
