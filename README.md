# UDC Keyboard

বাংলা Android keyboard (IME) — phonetic (Roman → বাংলা), Jatiyo ও Probhat fixed layout, English, suggestion, emoji, voice, clipboard, theme ও settings।

Clean-room পদ্ধতিতে নিজের original code, design ও dictionary দিয়ে তৈরি হচ্ছে। অন্য কোনো keyboard app-এর code, asset, logo বা dictionary data ব্যবহার করা হয়নি।

## অবস্থা

Planning ধাপ: recon ও architecture তৈরি (`replica/` ফোল্ডারে)। Full parity লক্ষ্য, ধাপে ধাপে build হবে।

## Build

Compile শুধু GitHub Actions-এ হয় (`.github/workflows/build.yml`) — local compile নয়। APK পাওয়া যাবে Actions run-এর artifact থেকে।

## নীতি

- Offline-first: typing data ফোনের বাইরে যায় না, account লাগে না।
- কোনো secret/keystore এই repo-তে থাকে না।
