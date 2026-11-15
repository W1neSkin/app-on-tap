# Plan

Status: a proposed way to build the idea in `idea.md`. Phases, file layouts, and the shell choice are proposals. The decisions listed in the idea are not.

Date: 15 November 2026.

Nothing here is implemented.

## Goal of the first working version

One sentence from a file on the PC becomes an APK the phone can install from a home-network URL. The generated app matches a small request (a list, notes, or a timer). The Android project that Gradle builds is ours. The model fills only allowed files inside it.

The phone client comes after that pipe works. Install-from-a-URL is already how LocAI is installed in this house, so it is a valid first delivery path.

## Phase 1 — prove the pipe

A script on the PC:

1. Reads a request from a text file.
2. Sends it to OpenRouter with a written contract: which files the model may return, and the rule that Gradle, the manifest, and permissions are fixed.
3. Parses a single structured reply. Rejects a reply that contains any other path, a permission, a dependency, or a URL the shell did not already allow.
4. Copies the accepted files into a copy of the shell.
5. Runs `gradlew assembleDebug` with `JAVA_HOME` pointed at Android Studio's bundled JDK. `java` is not on the system `PATH`.
6. Writes the APK where the phone can download it.

Success is an icon on a real phone, installed by the person from the browser, for one of the three sample requests. A failed compile may be sent back to the model twice, with only the error excerpt and the allowed files. The third failure is shown to the person and stops.

This phase has no chat UI. Clarifying questions can be answered by editing the text file.

## Phase 2 — the phone client

A separate Android app, not a new screen inside LocAI. It can reuse the same ideas: home Wi-Fi, a bearer token, the PC as the only server.

The client needs:

- A place to describe the app, by typing.
- The questions from OpenRouter, and a way to answer them.
- A short design to accept before any build starts.
- States the person can understand: drafting, waiting, building, ready, failed.
- A button that downloads the APK and opens the system installer.

Install uses the package-install session API and `REQUEST_INSTALL_PACKAGES`. The person must grant "install unknown apps" to this client once. The client then starts the system dialog. It still cannot finish the install by itself.

The client talks to the PC over HTTP on the LAN. From a high `targetSdk`, cleartext HTTP is blocked unless a network security config allows it. LocAI already uses cleartext on the LAN. The client has to allow it on purpose, limited to the house, not to the whole internet.

Voice input is not part of this phase. A messy typed note is enough to test the local model's "tighten this edit" job later.

## Phase 3 — updates

Each generated app has a record on the PC:

- The confirmed text that was sent out
- The accepted spec and source
- The `applicationId`
- The `versionCode`
- The path to that app's keystore

A change request loads that record. OpenRouter receives the new instruction, the spec, and the allowed files. It does not receive the keystore, `.env`, or unrelated projects.

The next APK uses the same package name and the same key, with `versionCode` increased by one. Android then offers an update. Data inside the app survives an update and dies on uninstall.

Suggested package name: `tap.home.<slug>`, where `<slug>` is a short lowercase name taken from the title, checked so two apps do not share it.

Suggested signing: one keystore per generated app, under `data/`, never in git. One shared house key would let a leaked key update every generated app. Per-app keys cost a directory and a stable record.

## Phase 4 — local model edges

Only after a normal online order works.

- Outbound confirmation screen: show the exact text, with personal-data hints beside it. Sending requires the person's confirmation even if the local model is stopped.
- Edit tightening: used only when the change request is long or messy. The stored spec is always sent with it.
- Offline: if OpenRouter is down, do not ask the 27B model to invent an app. Offer a named copy of a stock list, notes, or timer, and label it as the plain version.

## Shell options

The shell is the Android project we control. The model never sees a blank directory.

**Option A — WebView and HTML.** One Activity hosts a WebView. The model writes `assets/www` only. Gradle almost never changes, so a compile failure is rare. The model is better at HTML than at Kotlin. The WebView must refuse remote pages, refuse file access outside the assets, and keep JavaScript on the local page only. App data can live in the page's local storage, which survives an update.

**Option B — our screens, model's spec.** The project is Kotlin and Jetpack Compose, written by us. The model returns a small JSON document: title, screens, fields, actions. Our code draws it. The model writes no Kotlin. A bad spec fails validation before Gradle runs. This needs a real spec language, which Option A does not.

**Option C — the model writes Kotlin inside the shell.** The most flexible, and the most likely to fail compile, loop, and waste paid calls. Leave it until A or B is boringly reliable.

Proposed order: build Option A in Phase 1, because the unknown is the path from a sentence to an installed icon. Move the product to Option B once that path works, because a strong model is then spent on the design, and Gradle is not asked to compile model-written Kotlin. Reviewers should object if Option A is a trap we would have to throw away, or if Option B is small enough to be the first shell.

Phase 1 can ship a debug APK. A debug app is easier to inspect and is marked debuggable. A release APK signed with the per-app key should replace it as soon as the pipe works, before updates matter.

## Order record

Kept on the PC under `data/apps/<id>/`, which git ignores:

```text
request.md      confirmed text that left the house
spec.json       accepted design
src/            accepted files only
app.apk         last build
build.log       last Gradle log
meta.json       applicationId, versionCode, keystore path, state
```

`meta.json` is the source of truth for an update. A summary written by the local model is not.

## API sketch

The phone talks only to the PC. Token in `Authorization: Bearer`. Sketch, not a contract:

| Call | Purpose |
| --- | --- |
| `POST /orders` | Start from a description. |
| `GET /orders/:id` | State, questions, short design, error. |
| `POST /orders/:id/reply` | Answer a question. |
| `POST /orders/:id/confirm` | Accept the design and start the build. |
| `GET /orders/:id/apk` | Download the built file. |

States: `drafting`, `waiting_for_user`, `building`, `ready`, `failed`.

The APK route should require the same token unless a review gives a better reason to leave it open on the LAN.

## This computer

These facts are already true. A plan that needs a different machine is the wrong plan.

- Windows PC. Ryzen 9 9950X3D, 96 GB RAM, RTX 5070 Ti with 16 GB.
- The local model stays loaded on the GPU. Gradle runs on the CPU. Memory is enough for both.
- Android Studio is installed. The JDK to use is `C:\Program Files\Android\Android Studio\jbr`.
- Android SDK: `%LOCALAPPDATA%\Android\Sdk`. Platforms present: 34, 36, 36.1. Build-tools present: 34.0.0, 35.0.0, 36.0.0, 36.1.0.
- `adb` is installed. It is for debugging the shell on a cable. The product path is a download over Wi-Fi.
- `java` is not on `PATH`.
- The first Gradle run will download the wrapper and dependencies and will be slow. Later runs should be tens of seconds once the daemon is warm. The model call is extra. A full order is minutes, not seconds.
- home-llm already serves a phone on port 8765 with a bearer token, and serves `LocAI.apk` on that port. app-on-tap should be its own process and its own token. It should not be mixed into the LocAI chat.

Proposed SDK for the shell: compile against a platform already installed, target 34 for the first build. Reviewers should say if sideloading in 2026 makes that a mistake.

## How the strong model is called

- The PC calls OpenRouter. The phone never does.
- Pin a stable model id. Do not pin a dated snapshot that OpenRouter will retire.
- Send the contract and the allowed file slots. Do not send the Android SDK, the keystore, or unrelated repos.
- Ask for one structured object: a short design the person can read, plus the allowed files.
- On a compile error, send the error excerpt and those files again. Stop after two repairs.
- Default to a cheap coding model. Call a premium model only for the second repair, or when the cheap model returns a spec the validator rejects twice. OpenRouter's Auto Code router is an alternative to picking the ids by hand. Reviewers should say whether a router hides a failure we would rather see.

The local model is the wrong tool for this section. Its context is 16384 tokens and its code at Q3 is not reliable enough to author the shell contents.

## Rules the PC enforces in code

These are checks, not prompt lines. A model that ignores the prompt must still fail the check.

- Allowed relative paths only. No `..`, no absolute paths, no Gradle files, no manifest.
- No new dependency lines anywhere in the returned files.
- No permissions beyond the shell's fixed set.
- No cleartext or remote URL in the generated app unless a later version has an explicit, human-approved exception.
- Reject a package name that does not match `tap.home.<slug>`.
- Refuse requests for SMS, contacts, camera, microphone, accessibility, device admin, covert tracking, or another person's accounts, before any model call.
- Never log the OpenRouter key or a keystore password.

The abliterated local model must not be the thing that enforces this list.

## Risks

- **The shell is too small.** Real requests will ask for a second screen, a date, or a total, and Option A will become a pile of special cases. Option B has the same risk inside the spec language.
- **The shell is too large.** A general app runtime is a product of its own. Phase 1 should not try to be one.
- **Paid loops.** A model that "fixes" a compile by rewriting Gradle will burn calls and can execute code on the PC if a check is late. Validation happens before Gradle runs.
- **Debug APKs left on the phone.** Fine for a day of testing. A bad default if updates start from that APK.
- **Personal data in the prompt.** Confirmation of the exact outbound text is the control. Highlighting by the local model is only a hint.
- **Lost keystore.** If the keystore is lost, Android will not update the installed app. The plan needs the keystore on disk and a note that it is not in git. A backup rule is not written yet.
- **LAN trust.** A token stops a casual guest. It does not stop a hostile device already on the Wi-Fi. That is accepted for this house, and it should stay written down.
- **Cleartext to the PC.** Required for the simple LAN setup, and it must be limited in the client. The generated app does not get that exception.
- **Time.** The person waits minutes. The client has to show that the wait is a build, not a crash.

## Open questions

A review should answer these. The answers are not decided.

1. Is Option A the right first shell, or is Option B small enough to start there?
2. Is a separate phone app right, or should this be a mode of LocAI?
3. What is the smallest spec that can express a list, notes, and a timer without letting the model write code?
4. Should the APK download require the bearer token?
5. Is target SDK 34 the right first setting on this machine?
6. Debug APK for Phase 1, or a signed release APK from the first successful build?
7. One keystore per app, or one keystore for the house?
8. Which OpenRouter model id should be the default, and when is a premium model worth its cost?
9. What, if anything, should the local model do beyond the three jobs in the idea? A job that only justifies the hardware should be cut.
10. What breaks on a current Android phone when a home client asks it to install an APK from a LAN HTTP URL?
