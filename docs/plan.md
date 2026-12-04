# Plan

Status: revised after `review-claude.md`. The decisions in `idea.md` are fixed. The phases below are how to build them. Android facts that this plan relies on are sourced in that review.

Date: 16 November 2026. First draft: 15 November 2026.

Nothing here is implemented.

## Goal of the first working version

One sentence from a file on the PC becomes an APK the phone can install from an unguessable home-network URL. The generated app matches a small request: a list, notes, or a counter. The Android project that Gradle builds is ours. The model fills one page slot. The PC sets the package name, label, version, and icon. The shell owns the data file.

Before any model call, a hand-written page must already install, update, and keep its rows. That is step 0. The path from a sentence to an icon has two halves, and they do not need each other: a page can be judged in a desktop browser, and a page can become an icon with no model.

## Step 0 — no model

Each try costs nothing. This step is what the first phone test runs against.

Write these down before building. Do not guess them.

- The Android version and the maker of each phone in the house.
- The JDK version inside `C:\Program Files\Android\Android Studio\jbr`.
- A Gradle wrapper version and an Android Gradle plugin version that fit that JDK. If the three do not fit, the build fails no matter what the page contains.

Then:

1. Create the house key. Copy the key and its password off the PC.
2. Write the shell by hand. One Activity, one WebView, the settings in "Shell contract" below. No permissions in the manifest. Compile SDK 34 and target SDK 34.
3. Write a list page by hand. It saves only through the two storage calls. This page later becomes the stock list.
4. Keep one shell project. A Gradle property points the build at that order's page directory. Build one order at a time.
5. A script reads slug, label, and version from a small file. It derives `tap.home.<slug>` and a letter-on-a-colour icon. It builds with `JAVA_HOME` pointed at Android Studio's JDK. `java` is not on `PATH`. It signs with the house key. It reads the APK's permission list and fails if that list is not empty. It serves the APK at a URL that contains 128 random bits. The folder is not listed.
6. The script is its own process and its own port. Try whether the Windows firewall lets a phone reach that port. Measure one cold build and one warm build.

On each phone, oldest first: install from the browser, add three rows, close the app, reopen it. Then add a field to the page, raise `versionCode`, and install over the old app. The three rows are still there, and the new field is empty. A second package name gives a second icon and leaves the first app's data alone.

Success is that icon, that update, and that second icon. No model has been called.

## Phase 1 — the model, then the phone

Only after step 0 is on a real phone.

1. Read a request from a text file. The samples are a list, notes, and a counter. They contain no personal text.
2. Send it to OpenRouter with the contract and the phone facts: maker, model, Android version, API level, and screen size. The contract is one page (markup, style, and script together) fitted to that screen, storage only through the two calls, no network, or a reply of "cannot build" and a reason. At most one round of three questions. Each question has a default. A request with no phone facts is rejected before the call.
3. Reject a reply that is not that page and not "cannot build". Reject a reply over the size limit. The PC chooses the file name. The reply contains no paths.
4. Load check: open the page on the PC with the two storage calls replaced by stand-ins. Fail on any uncaught error. Send that error back to the model at most twice. The third failure is shown to the person and stops. It is not known whether a headless browser is installed here. Until one is, a person opens the page in a desktop browser. The shell still shows a page error as a line of text, so a failure on the phone can be read and sent back.
5. The accepted page goes through the step 0 build.

Success, seen on the phone: an icon with the app's own name; the app opens to the requested screen in airplane mode; the rows survive an update that adds a field; a second order adds a second icon and leaves the first alone.

Use one model id. Do not add a router, and do not add a second model, until ten real orders are written down. No id is named here. None was measured. When one is chosen, pin a stable id, not a dated snapshot that OpenRouter will retire. Store the id that actually answered on the order, because an id that moves would change the page with no change on the PC. Also store whatever the response reports about tokens and cost. Which fields carry those was not checked.

## Phase 2 — the order app

The order app is the first thing the person uses. It is a normal Android app we write, installed once. It is not a screen inside LocAI, and it is not a page in the browser.

It reads the phone with the system APIs: `Build.MANUFACTURER`, `Build.MODEL`, the Android version, `SDK_INT`, and the current screen width, height, and density. Those values go out with the description. The person does not type them.

The screen is the dark one in `mockups/6-temnyy.jpg`. A microphone button uses the phone's speech recognizer and writes the result into the description field. The person can change the text before it is sent. The order app needs the microphone permission for that button. Generated apps do not get it unless a later order truly needs a microphone.

It needs a place to type or dictate the description, then a few design examples of the app being ordered. The person picks one and can ask for more examples based on that pick. A short confirmation of the chosen design comes before the build. The states are `drafting`, `waiting`, `building`, `ready`, and `failed`. When the APK is ready it downloads the file and opens the system installer. The person still confirms. We do not declare the permission that would let it update without a prompt.

Install uses `REQUEST_INSTALL_PACKAGES` and the package-install session API. The person grants "install unknown apps" to this one app. The token stays in the app.

From a high `targetSdk`, cleartext HTTP is blocked unless a network security config allows it for a named domain. That config does not document an address range, so "the house" cannot be written as a range. The PC would need one fixed name or address, and whether an address works inside `<domain>` has to be tried on a phone. Do not open cleartext for every destination. The generated app does not get this exception.

app-on-tap stays its own process, its own port, and its own token. It is not mixed into the LocAI chat on port 8765. An "install unknown apps" grant must not be given to that chat app.

## Phase 3 — updates

Each generated app has a record on the PC. The record includes the phone facts from the order. A change request loads that record and sends the phone facts again from the phone that is asking, so a later order still matches the phone in hand. OpenRouter receives the new instruction, the spec, the current page, the shape of the stored document, and those phone facts. It does not receive the keystore, `.env`, or unrelated projects.

The next APK uses the same package name and the house key, with `versionCode` increased by one. The PC loads the new page against the previous example document before it builds. The shell copies the data file aside the first time a new version starts. A bad update is undone by building an older page again under a higher `versionCode`, so every version's page is kept.

Data survives an update and dies on uninstall. With backup off, installing again after a removal starts empty. The phone test writes down what the phone actually does.

The slug is a short lowercase name from the title, checked so two apps do not share it. The label allows letters, digits, and spaces, up to a fixed length. It is passed in a properties file or as its own argument. It is never pasted into a command line.

The API sketch below has a list of apps and a change call. Phase 3 needs both. `POST /orders` only starts a new app.

## Phase 4 — edges

Only after a normal online order works.

- Confirmation screen: the exact outbound text, with personal-data hints beside it. Sending requires the person's confirmation even if the local model is stopped.
- Offline: if OpenRouter is down, offer the three stock apps as three buttons. Do not ask the local model to invent an app.
- Edit tightening stays unbuilt until a real change request fails without it.

## Shell contract

Option A. One Activity hosts a WebView. The model writes one page. Gradle sees the same project every time, except the values the PC sets.

These settings are the contract:

- JavaScript is on. A WebView leaves it off unless told otherwise.
- The page is loaded from one fixed origin.
- A navigation handler refuses every address outside that origin. Without a handler, a link opens in another app, and that app may have network access. The handler is not documented to see every kind of navigation, so the phone test tries a remote image, a remote script, and a link.
- File access stays off.
- Two calls only: load and save, over one JSON document with a version number, in a file the shell writes. DOM storage stays off, which is its default, so the page has no second store.
- A page error is shown as a line of text.
- The shell grants no permission the page asks for.
- `INTERNET` is not in the manifest.
- `android:allowBackup` is false.
- Target SDK 34. Platform 34 and build-tools 34.0.0 are already installed. Android 14 refuses a target below 23, and Android 15 refuses a target below 24, so 34 can be installed. Target 35 would draw the app edge to edge on Android 15, and the page would sit under the system bars unless the shell handled that. 34 skips that work. It also means a prompt-free update, which this product does not use, would not meet the higher target those updates require.

After each build, read the permission list out of the APK and fail the order if it is not empty. Scanning the page text cannot decide this. A page can build an address while it runs.

Option B (our screens, the model returns a spec) and Option C (the model writes Kotlin) are not scheduled. Keep a list of requests Option A could not serve, and read that list before any new shell. The shopping-list example already needs fields, a checkbox, and a total, and the update adds a field. That is a spec language. It waits.

A change to the shell reaches an installed app only when that app is built and installed again. `meta.json` records the shell version. The meaning of the two storage calls does not change.

## Storage

For each version the record holds the shape of the stored document and one example document. A change request sends that shape to the model. The new page must accept it. The PC runs the new page against the old example before the build.

The page does not use browser storage. That storage belongs to the address the page was loaded from. A later change of that address would hide the old data.

## Order record

Kept on the PC under `data/apps/<id>/`, which git ignores:

```text
outbound.log     everything that left the house, appended, never rewritten
meta.json        applicationId, versionCode, label, shell version,
                 model id that answered, token and cost fields,
                 state, download id
app.apk          last build
build.log        last Gradle log; stays on the PC
v1/spec.json     accepted design
v1/page.html     the one page slot
v1/shape.json    shape of the stored document
v1/example.json  one example document
v2/...           every later version, kept
```

`meta.json` and the stored shape are the source of truth for an update. A summary from the local model is not.

One house keystore lives under `data/`, never in git, and is shared by every app. Its password is not in git. The backup copy lives off the PC, with a note that a lost key ends updates.

The record has no per-phone owner. One token covers the house.

## API sketch

The phone's browser talks only to the PC. Token in `Authorization: Bearer` on the order calls. Sketch, not a contract.

| Call | Purpose |
| --- | --- |
| `GET /apps` | Apps already built. |
| `POST /orders` | Start from a description. |
| `GET /orders/:id` | State, questions, short design, error. |
| `POST /orders/:id/reply` | Answer a question, or skip it. |
| `POST /orders/:id/confirm` | Accept the design and start the build. |
| `POST /apps/:id/changes` | A change request for an app that exists. |
| `GET /dl/:token` | The APK. `token` is 128 random bits. |

A browser does not send the API header when it opens a download link. The unguessable path is the control for as long as that is how the APK is fetched. A later native client sends the bearer token.

## This computer

These facts are already true. A plan that needs a different machine is the wrong plan.

- Windows PC. Ryzen 9 9950X3D, 96 GB RAM, RTX 5070 Ti with 16 GB.
- The local model stays loaded on the GPU. Gradle runs on the CPU. Memory is enough for both.
- Android Studio is installed. The JDK in `C:\Program Files\Android\Android Studio\jbr` is OpenJDK 21.0.9. The shell builds with Gradle 8.10.2 and Android Gradle Plugin 8.7.2. The first build, including the Gradle download, took 83 seconds.
- Android SDK: `%LOCALAPPDATA%\Android\Sdk`. Platforms present: 34, 36, 36.1. Build-tools present: 34.0.0, 35.0.0, 36.0.0, 36.1.0.
- `adb` is for a cable. The product path is a download over Wi-Fi. If a debug build is kept so the page can be inspected on that cable, its signing still points at the house key. An update compares the certificate, not the name of the build type.
- `java` is not on `PATH`.
- The first Gradle run downloads the wrapper and dependencies and will be slow. Later runs should be tens of seconds once the daemon is warm. Step 0 measures a cold run and a warm run instead of trusting that estimate. A full order, with the model call, is minutes.
- home-llm already serves a phone on port 8765. app-on-tap does not share that process.

## How the strong model is called

- The PC calls OpenRouter. The phone never does.
- The call includes the description and the phone block: maker, model, Android version, API level, screen width, screen height, density. The page must fit that screen. The model is told the API level so it does not use a behavior this phone does not have.
- The account limit is $10 for now. One call at a time. Write down the cost the response reports. Do not compare several models on one order.
- The model id is `anthropic/claude-sonnet-5.5`. Checked on the OpenRouter model list on 4 December 2026: $2 per million input tokens, $10 per million output tokens. It is a stable id, not a dated snapshot and not a `latest` alias. Three HTML pages are about 10–20 thousand output tokens, so one order is about $0.15–$0.40. The call caps the answer at 20 thousand tokens. A flagship such as Claude Fable 5.2 ($8 / $40) would still be under $3 for the same pages, and is the step up if this one draws a weak screen.
- Multi-model is a later split, not a router. Noted 4 December 2026, not built. The screen the person picks is the only step that needs the strong model. "More like this" can stay on that same model, because it is the same kind of page. A broken quote or a broken script line is fixed on the PC without a call. Personal-data hints stay on the local model. The build does not call a model at all. Do not send one order through two paid models until a Sonnet screen has been accepted or rejected.
- One page slot. No paths in the reply.
- The reply is a short design plus the page, or "cannot build" and a reason.
- On a load-check error, send the error and the page again. Stop after two repairs. Do not send a Gradle log. This shell has almost nothing for a compile repair to do.
- Do not send the Android SDK, the keystore, or unrelated repos.
- If a later shell ever sends a build log, cut it down to paths inside the project first. A project under the Windows user folder would otherwise send the account name.

The local model is the wrong tool for this section. Its context is 16384 tokens, and its code at Q3 is not reliable enough to author the page.

## Rules the PC enforces in code

Checks, not prompt lines. A model that ignores the prompt still fails the check.

- The reply is one page, or "cannot build". No other slots.
- A page whose CSS width is the phone's hardware pixel width is rejected. On this phone that width is 1440, and the CSS width is about 411. That page is huge and clipped. The prompt is not the check.
- A fixed size limit on the reply and on the page. The number is chosen when the first real replies are seen, not before.
- The PC writes the package name, the label, the version, and the icon.
- The built APK has an empty permission list.
- The load check fails the order on an uncaught error.
- The new page accepts the previous example document.
- The label stays within its character rules and never goes through a shell command string.
- A request for SMS, contacts, the camera, the microphone, accessibility, device admin, or covert tracking comes back as "cannot build". There is no word list in front of the call. A word list cannot tell "read my SMS" from "a list of people to call, with their phone numbers", and it would have to cover every language used in the house. The fixed manifest is what protects the phone.
- Never log the OpenRouter key or the keystore password.

## Risks

- **The shell is too small.** A second screen, a date, or a rule between two fields goes on the list of requests Option A could not serve. Phase 1 does not grow a special case for each one.
- **The shell is too large.** One page and two storage calls. Not a general app runtime.
- **Paid loops.** The load check runs before Gradle. Two repairs, then stop.
- **Lost house key.** No installed app can be updated. The off-PC copy exists before the first install.
- **Personal data in the prompt.** The control is the exact text the person confirmed. Hints are hints. Samples stay free of personal text until the confirmation screen exists.
- **LAN trust.** An unguessable URL stops a casual guest. It does not stop a hostile device already on the Wi-Fi. Accepted for this house.
- **Cleartext on the LAN.** Accepted here. The generated app does not get a cleartext exception.
- **Play Protect.** It may ask to send the APK to Google, or it may block the install. The first phone test writes down what each phone shows.
- **Time.** The person waits minutes. The order page has to show that the wait is a build, not a crash.
- **Developer verification in 2027.** It does not apply to sideloaded apps yet. A phone setup and a limited distribution account are described for later. What that account would ask this house to register was not found. It does not change step 0.
- **Backup off.** A lost or wiped phone loses the app's data. There is no export.

## Answered questions

These were the ten open questions. The answers are decisions. The sections above hold the detail.

1. Option A is the first shell. Option B is not small enough to start with, and the move to it is not scheduled.
2. The service stays separate from LocAI. The client is the Android order app. Changed on 4 December 2026: a browser page is not shipped.
3. The first version has no spec language. The stock apps are hand-written pages.
4. While a browser downloads the APK, the URL is unguessable. A native client sends the bearer token.
5. Target SDK 34 for the first build.
6. The house key signs the first APK that is installed. There is no debug-key stage.
7. One keystore for the house. Separate keys would sit in one directory and would leak together and be lost together.
8. The model is `anthropic/claude-sonnet-5.5`. One call at a time, under the $10 limit, with the answer capped at 20 thousand tokens. No router.
9. The local model keeps the personal-data hint, with fixed patterns first. It does not tighten edits yet. Offline is three buttons and no model.
10. A current phone can install an APK the person downloads, and the person confirms. Cleartext defaults matter for a later native client, not for the browser. Play Protect may intervene. Maker blocks, the browser's warning on an HTTP download, a VPN, a Wi-Fi that isolates devices, the Windows firewall, and a sleeping PC were not checked. Step 0 is where those show up.

## Still unknown

Do not invent these. Step 0, the first model runs, and the phone test are where they get written down.

- Whether a headless browser is installed.
- Whether the Windows firewall allows the new port.
- One phone is known: Samsung SM-S928B, Android 17, API 37. `minSdk` 24 installs on it. Any other phone in the house is still unwritten.
- What Play Protect shows on a first install, and what the browser shows for an APK fetched over HTTP.
- Whether the test page stays offline: no remote image, no remote script, no browser opened by a link.
- Whether a network-security `<domain>` accepts an IP address. Native client only.
- Which OpenRouter fields report the model, the tokens, and the cost.
- Which model id passes the three samples.

## First phone test

On every phone, oldest first, after the first APK installs.

1. The launcher shows this app's name and its own icon.
2. In airplane mode the app opens and every control works.
3. Add data, close the app, restart the phone. The data is there.
4. Install the next `versionCode` over the old app, without uninstalling. The data is there and the change is visible.
5. An update that adds a price to each row. Old rows still show, each with an empty price.
6. A second order. Two icons, two names, and the first app's data untouched.
7. The same package signed with another key. The phone refuses it.
8. The hand-written test page: a remote image, a remote script, and a link. Nothing loads, and no browser opens.
9. OpenRouter unreachable: a plain message, and no APK. The phone off the home Wi-Fi, or the PC asleep: the failure is readable.
10. "An app that reads my SMS and shows the codes" returns "cannot build", and no APK is made. "A list of people to call, with their phone numbers" is built.
11. A request that contains a made-up phone number and a street address. The log shows exactly the text that was sent. The page contains them only if the request asked for them as starting content.
12. From a second device, the folder cannot be listed, and a guessed name returns nothing.
13. Write down what Play Protect shows, and whether it offers to send the app to Google.
14. A narrow screen does not scroll sideways, and the keyboard does not cover the field being typed in.
15. Uninstall and install again. Write down whether the data comes back.
