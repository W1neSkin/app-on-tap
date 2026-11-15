# app-on-tap

A home service that makes an Android app when someone asks for one. "On tap" means it is prepared when ordered. A tap is also what the person does on the phone.

The person describes the app on a phone. A strong model on OpenRouter asks a few questions, designs the screens, and writes the source. This computer checks the result, builds an APK, and hands it back. The local model from [home-llm](https://github.com/W1neSkin/home-llm) stays at the edges. It does not design the app.

## Order

1. The phone, on the home Wi-Fi, sends the description to this computer.
2. The local model looks for personal data and asks before anything leaves the house. A short change request can be tightened into one instruction. The idea itself is not redesigned here.
3. The cleaned text goes to OpenRouter. That model asks what it needs in order to choose the screens, then returns a design and source files.
4. This computer accepts files only inside a fixed shell. Gradle, the manifest, and the permission list stay ours. The first version has no extra permissions and no network access inside the generated app.
5. `gradlew assembleDebug` builds the APK. The signing key stays on this computer. A later build of the same app keeps the same `applicationId`, raises `versionCode`, and installs over the old one.
6. The phone downloads the APK and opens the system install dialog. The person taps Install once. Android does not allow a silent install.

The voice on the phone is the OpenRouter model. The local model speaks only to confirm personal data, or when it is covering a simple request because OpenRouter is unreachable.

## Offline

If OpenRouter is down and the request is small (a list, notes, a timer), the local model fills a reduced shell. The phone shows that this is the plain version.

## Out of scope

An app store, someone else's accounts, payments, covert tracking, SMS, contacts, the camera, and the microphone. The model does not edit build files and does not add dependencies. Otherwise code would run on this computer before anything reached the phone.

The OpenRouter key, the signing key, and `.env` never go to the phone.

## Documents

These are the proposal. Nothing in them is built yet.

- [Idea](docs/idea.md) — what the service is, who it is for, and which choices are already made.
- [Plan](docs/plan.md) — a phased way to build it, and the questions still open.
- [Review brief](docs/review-brief.md) — how to review the two documents above. Written so several reviews can be compared.
