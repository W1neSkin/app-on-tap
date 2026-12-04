# Idea

Status: revised after the review in `review-claude.md`. The repository holds this description only. No app is built yet.

Date: 16 November 2026. First draft: 15 November 2026.

## What this is

app-on-tap is a home service that makes an Android app when someone asks for one.

A person describes the app on their own phone. A strong model, reached through OpenRouter, asks one short round of questions, designs the screen, and writes one page. The home PC checks that page, builds an APK, and gives it back to the phone. The person confirms the system install dialog. A new icon appears on the launcher.

"On tap" means the app is prepared when it is ordered. A tap is also what the person does on the phone.

This is for one household. The phone and the PC sit on the same Wi-Fi. It is not a public service and it does not publish to an app store.

## What done looks like

The person types a request such as "a shopping list with checkboxes and a total". The order app adds the phone it is running on: maker, model, Android version, and screen size. A few minutes later the phone offers an install. After one confirmation, the new app is on the launcher. Its screen fits that phone.

The app's data stays on the phone, in one JSON file the shell owns. The page does not pick its own storage keys. A later sentence, "add a price on each row", builds an update of that same app. The update keeps the package name and the house signing key, raises `versionCode`, and still shows the old rows. New fields on old rows are empty until the person fills them.

The person can see the questions, the short design, and the fact that a build is running. They are not handed a raw Gradle log. A page that fails to load is the failure they see, as one line of text.

## What a generated app may be

A small local tool for one person. No account. The first samples are a list, notes, and a counter. One screen around data stored in the shell's file.

A timer that rings while the phone is locked is not a first sample. It needs a notification permission, and the first apps have none.

## What a generated app may not be

- A Play Store listing, or anything that needs a store account
- Payments, login, push notifications, maps
- A camera pipeline, SMS, contacts, the microphone
- Accessibility, device admin, or any other high-risk permission
- Covert tracking of another person
- An app that needs a new library, a new permission, or a model-written Gradle file
- An app whose page chooses the package name, the icon, or where data is stored

The generated app has no network access of its own. The order app on the phone does use the home network. The app that gets installed does not.

## Actors

**Phone.** One app, written by us, stays on the phone. The screen is dark, as in `mockups/6-temnyy.jpg`: near-black background, one blue button, the phone shown as a short chip. The person describes the app by typing or by the microphone button. Speech becomes text in the same field, and the person can edit it before sending. With every order the app sends the phone it is installed on: maker, model, Android version, API level, and screen width, height, and density. The order app shows the questions, the short design, and the build. It downloads the APK and opens the system install dialog. It does not call OpenRouter. It does not hold the signing key. There is no browser step in front of this.

**Home PC.** Holds the OpenRouter key and the house signing key. Calls the strong model. Checks the returned page. Derives the package name, label, version, and icon. Runs Gradle. Signs the APK. Serves the APK on an unguessable home-network URL.

**OpenRouter model.** Owns the conversation about the app. It receives the description and the phone facts, and it fits the screen to that phone. It may ask one round of up to three questions. Each question has a default, used if the person skips it. It then writes one page, or it replies "cannot build" with a reason. One model does this for the first version. A second, more expensive model waits until ten real orders have been recorded.

**Local model.** Already running in the house as [home-llm](https://github.com/W1neSkin/home-llm), alias `home-qwen`. It is a Qwen-class model around 27B parameters, quantized at Q3, with a context of 16384 tokens. The weights in use are an abliterated variant, so it will not reliably refuse an unsafe request. Refusal is a reply the strong model can give. The guarantee is the shell: a fixed manifest, no extra permissions, no network.

The local model is not a second designer. It does not ask the product questions. It does not write pages.

1. Before text leaves the house, help the person notice personal data. Fixed patterns (phone numbers, e-mail addresses, long digit runs) run first. The model is a hint for names and street addresses in free text. The person sees the exact text that will be sent and confirms it. Sending still requires that confirmation if the local model is stopped. The model does not silently pass or silently delete that text.
2. Tightening a messy change request is not built yet. The strong model already receives the stored spec and the change request. A rewrite by the weaker model can only drop a detail. This job waits until a real change request fails without it.
3. If OpenRouter cannot be reached, the order page offers three buttons: the hand-written stock list, notes, and counter. Each is labeled as the plain version. The local model does not invent that app.

## Where trust sits

- Secrets stay on the PC: the OpenRouter key, the house key, its password, and `.env`. A copy of the house key and its password is kept off the PC before the first install. If that key is lost, Android will not update any installed app.
- One house key signs every generated app. Those apps could be given access to each other only through the manifest. The manifest is ours and does not do that.
- The text of an order, the answers, later change requests, and the page the model writes leave the house when OpenRouter is called. Provider retention depends on the OpenRouter account and on the model provider. Sample requests in the first builds hold no personal text. The household checks the retention setting before real personal notes are used.
- In the first builds the outbound text is a file the person wrote. The confirmation screen, with the personal-data hints beside the exact text, comes before real personal notes are sent. Data typed into a generated app never passes through the PC or OpenRouter.
- Returned source is untrusted. The model fills one page slot. The PC chooses the file name. The model does not change Gradle, the manifest, dependencies, permissions, or the package name.
- The shell owns storage: load and save of one JSON document. The page has no second, private store.
- The person confirms every install and every update. A later native client could apply an update without a prompt, if it installed the first version and declared the permission Android documents for that. This product will not do that. It will not use device-owner mode or root.
- The APK download is an unguessable URL. The folder is not listed. A guest who guesses a name cannot pull someone else's APK.
- One household token. Every phone that has it can read every order. That is accepted for this house.
- Cleartext HTTP on the home Wi-Fi is accepted. A hostile device already on the Wi-Fi can read the order and the APK, and can swap an APK on a first install. After the first install, Android accepts an update only when the certificate matches the house key. This limit stays written down.
- Android Auto Backup is off, so "its data stays on the phone" stays true. A lost phone loses the data. There is no export yet.
- Play Protect may ask to send an unknown APK to Google, and it may block an install. Every generated APK is new to Google. The APK holds the page, including any part of the request the model wrote into it. It does not hold data the person types into the app later.
- The abliterated local model does not enforce any of this. Its hints are hints.

## Decisions already made

Chosen in conversation, then adjusted where the 16 November 2026 review showed the first draft would fail on a real phone. A later review should not spend itself renaming the product or moving the build into the cloud.

- The product name is app-on-tap.
- Documents and code in this repository are in English.
- The APK is built on the home PC. OpenRouter returns a page. It does not build, and it does not install.
- One APK per app. A page pinned to the home screen, or one player app full of shortcuts, is not this product. The shell-owned data file would let those exist later. They are not the plan.
- The strong model clarifies, designs, and writes the page.
- The local model does not run that conversation and does not write the page.
- The local model's only job in the first version is the personal-data hint. Stock apps are buttons. Edit tightening waits.
- The person confirms the system install dialog, including updates.
- The model does not write the build files, the manifest, the permission list, or the package name.
- The first generated apps have no extra permissions and no network access.
- The first shell is a WebView and one page. A move to a spec-drawn shell is not scheduled.
- The shell owns the data file. The page does not use browser storage.
- The PC assigns `applicationId` (`tap.home.<slug>`), the label, the icon, and `versionCode`.
- An update keeps that `applicationId` and the house key, and raises `versionCode`. Old rows survive.
- One house keystore signs every generated app. It is created before the first install. It is not the debug keystore.
- The only client is the Android order app on the phone. A browser page is not a step we ship.
- The order app is dark. It does not put the new order and the existing apps on one screen. Bottom tabs switch those views. Icons carry the navigation. Voice input is a microphone button, and the recognized text lands in the description field.
- During an order, the model shows a few design examples of the app being made. The person picks one and can discuss it. Further examples are variations of that pick. The build starts only after one example is accepted.
- Each order is its own app, with its own screen, fitted to the phone that sent the order. A hand-written list was a build test on 4 December 2026 and is not kept on the phone. It is not the shape of later apps.
- Every order sends maker, model, Android version, API level, and screen size. The model call includes those facts. An order without them is rejected.
- The service is for this household, on the home Wi-Fi, while the PC is on.
- The first samples are a list, notes, and a counter. A ringing timer is a later product decision.

## What a review should not assume

- Do not assume a public multi-tenant service, a cloud build fleet, or a store listing.
- Do not assume the phone may call OpenRouter directly.
- Do not assume a prompt-free update is the goal. It is possible for a later native client, and it is declined.
- Do not assume the local 27B model can write a correct page. It cannot be the author of the source.
- Do not assume a debug keystore, a per-app keystore, or browser storage.
