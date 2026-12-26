# UDC Keyboard — design specification

- **নাম / package:** UDC Keyboard / `xyz.repdoc.udckeyboard` (owner অনুমোদন 2026-12-26)
- **Token:** `tokens.json` — সব রঙ/মাপ শুধু token থেকে, component-এ raw মান নয়
- **Contrast:** 9/9 pair WCAG AA পাস (contrast.py দিয়ে যাচাই, 2026-12-26)
- **ভিত্তি:** Repdoc navy brand `#0B1424`, Anek Bangla, light mode default, Material Icons, UI-তে emoji নয় (emoji panel-এর ভেতরের emoji content ব্যতিক্রম)
- **Reference screenshot:** owner 2026-12-26 দুটো screenshot পাঠিয়েছেন (English caps + phonetic lowercase, dark theme) — local `replica/screens/`-এ, public repo-তে push হবে না। কাঠামো সেখান থেকে বোঝা, রঙ/আইকন নিজের।

## Reference থেকে দেখা কাঠামো (owner screenshot, 2026-12-26)

- উপরে toolbar সারি: বাঁয়ে layout/translate icon, তারপর emoji, theme/store, clipboard, text-edit, number pad, আরও option (…), ডানে mic। Suggestion থাকলে toolbar-এর জায়গায় suggestion শব্দ (বাংলা candidate) + mic থাকে।
- Key-এর কোণায় ছোট hint: প্রথম সারিতে সংখ্যা (Q=1 … P=0), দ্বিতীয় সারিতে চিহ্ন (@ # & * - ! ? ( )), তৃতীয় সারিতে " ' : / — long-press-এ ওই hint-এর অক্ষর।
- Shift ও backspace চওড়া, গাঢ় function রঙ; caps on হলে shift ভরা (filled), off হলে outline।
- নিচের সারি: `?123`, emoji, comma (long-press hint …), spacebar, period, enter। Bangla mode-এ period key-তে দাঁড়ি (।)।
- Spacebar-এ দুই পাশে তীর (◀ ▶) আর মাঝে layout নাম — English mode-এ "English", phonetic mode-এ "অভ্র"। Swipe-এ layout বদলের ইঙ্গিত এটাই।
- Key লম্বাটে (height > width), কোণা হালকা গোল, gap সরু।

## Keyboard surface (S02–S07)

```
┌─────────────────────────────────────────────┐
│ [emoji] [clipboard] [mic] [edit]  suggestion │  ← toolbar + suggestion strip (44dp)
│ candidate১ │ candidate২ │ candidate৩          │
├─────────────────────────────────────────────┤
│  q   w   e   r   t   y   u   i   o   p      │  ← key row (52dp portrait)
│   a   s   d   f   g   h   j   k   l         │
│ [⇧]  z   x   c   v   b   n   m  [⌫]         │
│ [?123] [🌐/বাংলা] [   space   ] [ . ] [⏎]   │
└─────────────────────────────────────────────┘
```

- Phonetic mode-এ key label Roman, composing text suggestion strip-এ বাংলা candidate হিসেবে; space = প্রথম candidate commit।
- Spacebar-এ বর্তমান layout-এর নাম (বাংলা / English / জাতীয় / প্রভাত); swipe = layout বদল, hold-drag = cursor সরানো।
- Function key (shift, backspace, enter, ?123) `key_function_bg` রঙে, letter key সাদা — চোখে আলাদা বোঝা যায়।
- Long-press: variant popup (যেমন সংখ্যা/চিহ্ন), popup key-এর উপরে, ছাড়লে commit।
- Key press feedback: `key_pressed_bg` + হালকা scale; শব্দ/কম্পন default বন্ধ? — settings-এ toggle, owner preview-তে সিদ্ধান্ত।
- Number row (small 36dp / large 48dp) settings থেকে; default small।
- Landscape: key height 40dp, একই layout, বাড়তি পাশের key নয় (জটিলতা এড়াতে)।

## Component তালিকা

| Component | Variant | State | Token |
|---|---|---|---|
| Key | letter, function, spacebar, enter, backspace | normal, pressed, long-press popup, disabled | key_bg, key_function_bg, key_pressed_bg, radius.key |
| Suggestion strip | word, next-word, emoji | empty (toolbar icon), filled, composing-highlight | suggestion_bg, text, accent |
| Toolbar | emoji, clipboard, voice, edit, settings icon | normal, active panel | Material Icons, text_secondary |
| Panel sheet | emoji, clipboard, quick-edit, number pad | open (keyboard-এর জায়গায়), closed | surface, radius.panel |
| Toggle row | settings | on (accent), off | accent, border |
| Slider row | height | value + live preview keyboard | accent |
| Theme card | gallery, builder preview | applied (navy border + check), not-applied | navy, border, radius.large |
| Permission prompt | mic, contacts | granted, denied (কারণ + settings link) | surface, error |
| Onboarding step | enable, set default, done | pending, done (success check) | navy, success |

## Screen অনুযায়ী design নোট (S01–S17)

- **S01 Onboarding:** navy header-এ "UDC Keyboard", ৩ ধাপের কার্ড (চালু করুন → default করুন → পরীক্ষা করুন), প্রতিটা ধাপে একটাই বড় বাটন, শেষ ধাপে test text field।
- **S02–S05 Keyboard:** উপরের surface; layout বদলালে শুধু key label বদলায়, কাঠামো একই — শেখার খরচ কম।
- **S06 Symbol / S07 Number pad:** একই key grid, panel আকারে।
- **S08 Emoji panel:** category tab (Material icon), grid, recent সবার আগে; system emoji font।
- **S09 Voice:** mic বড় বৃত্ত, listening অবস্থায় accent pulse, error হলে কারণ বাংলায় + আবার চেষ্টা বাটন।
- **S10 Clipboard:** কার্ড তালিকা, pin/delete icon, খালি অবস্থায় ব্যাখ্যা; sensitive text জমে না — এই কথা panel-এই লেখা থাকবে।
- **S11 Quick edit:** cursor arrow, select, copy/cut/paste বাটন সারি।
- **S12 Settings home:** তালিকা — Layout, Theme, Suggestion, Keyboard height, Voice, Clipboard, About/Licence (BSD attribution এখানেও থাকবে)।
- **S13 Layout picker:** radio তালিকা (Phonetic, জাতীয়, প্রভাত, English, Arabic, Chakma), প্রতিটার পাশে ছোট preview সারি।
- **S14 Theme gallery / S15 Builder:** নিজের theme কার্ড; builder-এ color picker + photo, live preview keyboard উপরে।
- **S16 Suggestion settings / S17 Height:** toggle/slider + live preview।

## যা এখনো অযাচাইকৃত / build ধাপে যাচাই হবে

- Jatiyo/Probhat/Arabic/Chakma keymap-এর সঠিক বিন্যাস — public layout standard থেকে যাচাই করে data ফাইল বানাতে হবে, অনুমানে নয়।
- Key height/gap আসল ফোনে আঙুলের জন্য ঠিক কিনা — owner device test।
- Anek Bangla key label-এ যুক্তাক্ষর ঠিক render হয় কিনা — না হলে key label-এ system font fallback।

## পাঁচ লাইনের সারাংশ

1. Token: navy `#0B1424` + light keyboard (`#E8EDF5` bg, সাদা key), Anek Bangla, contrast 9/9 AA পাস।
2. Keyboard কাঠামো সব layout-এ একই; শুধু key label বদলায়।
3. Component ৯টা, প্রতিটার state ও token নির্দিষ্ট।
4. অযাচাইকৃত: fixed layout keymap বিন্যাস ও আসল ফোনে key মাপ — build/device test-এ যাচাই।
5. পরের ধাপ: replica-build (vertical slice) — owner preview অনুমোদনের পর।
