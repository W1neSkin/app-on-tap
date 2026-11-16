# app-on-tap

A home service that makes an Android app when someone asks for one. "On tap" means it is prepared when ordered. A tap is also what the person does on the phone.

The person describes the app in the phone's browser. A strong model on OpenRouter asks one short round of questions, designs one screen, and writes one page. This computer checks the page, builds an APK, signs it with the house key, and hands it back. The local model from [home-llm](https://github.com/W1neSkin/home-llm) does not design the app and does not write the page.

## Order

1. The phone, on the home Wi-Fi, opens a page this computer serves and sends the description.
2. Before real personal notes are used, the person confirms the exact text that will leave the house. Fixed patterns mark phone numbers, e-mail addresses, and long digit runs. The local model only hints at names and street addresses.
3. The text goes to OpenRouter. That model may ask up to three questions, then returns one page, or it says it cannot build the request.
4. This computer accepts that one page and nothing else. It chooses the package name, the label, the icon, and the version. Gradle, the manifest, and the permission list stay ours. The page stores data only through two calls the shell provides. The first version has no permissions and no network access inside the generated app.
5. Gradle builds the APK and the house key signs it. A later build of the same app keeps the same `applicationId`, raises `versionCode`, and installs over the old one. Old rows are still there.
6. The phone downloads the APK from an unguessable URL and opens the system install dialog. The person taps Install. Updates ask for the same confirmation.

## Offline

If OpenRouter is down, the order page offers three plain apps that were written by hand: a list, notes, and a counter. The phone shows that this is the plain version. The local model does not invent one.

## Out of scope

An app store, someone else's accounts, payments, covert tracking, SMS, contacts, the camera, and the microphone. A timer that rings while the phone is locked is also out of the first version, because it needs a notification permission. The model does not edit build files, does not add dependencies, and does not choose where data is stored.

The OpenRouter key, the house signing key, and `.env` never go to the phone. A copy of the house key is kept off this computer before the first install.

## Documents

These are the proposal. Nothing in them is built yet.

- [Idea](docs/idea.md) — what the service is, who it is for, and which choices are already made.
- [Plan](docs/plan.md) — step 0, the phases, and what is still unknown.
- [Review brief](docs/review-brief.md) — how the proposal was reviewed. Written so several reviews can be compared.
- [Review](docs/review-claude.md) — the review the current idea and plan were revised from.
