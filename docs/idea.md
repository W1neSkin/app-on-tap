# Idea

Status: proposal for review. The repository holds this description only. No app is built yet.

Date: 15 November 2026.

## What this is

app-on-tap is a home service that makes an Android app when someone asks for one.

A person describes the app on their own phone. A strong model, reached through OpenRouter, asks whatever it still needs to know, designs the screens, and writes the source. The home PC checks that source, builds an APK, and gives it back to the phone. The person confirms the system install dialog. A new icon appears on the launcher.

"On tap" means the app is prepared when it is ordered. A tap is also what the person does on the phone.

This is for one household. The phone and the PC sit on the same Wi-Fi. It is not a public service and it does not publish to an app store.

## What done looks like

The person types or dictates a request such as "a shopping list with checkboxes and a total". A few minutes later the phone offers an install. After one confirmation, the new app is on the launcher. Its data stays on the phone.

A later sentence, "add a price on each row", builds an update of that same app. The update keeps the package name, the signing key, and the data already stored in the app.

The person can see the questions, the short design, and the fact that a build is running. They are not handed a raw Gradle log unless the build cannot be repaired.

## What a generated app may be

A small local tool for one person. No account. Examples: a list, notes, a tracker, a timer, a calculator, cards, a form, a quiz. One screen or a few screens around data stored inside the app.

## What a generated app may not be

- A Play Store listing, or anything that needs a store account
- Payments, login, push notifications, maps
- A camera pipeline, SMS, contacts, the microphone
- Accessibility, device admin, or any other high-risk permission
- Covert tracking of another person
- An app that needs a new library added to the build
- An app the model invents a Gradle file for

The first version also gives the generated app no network access of its own. The phone client that takes the order does use the home network. The app that gets installed does not.

## Actors

**Phone client.** Takes the description, shows questions and a short design, downloads the APK, and starts the Android install dialog. It does not call OpenRouter. It does not hold the signing key.

**Home PC.** Holds the OpenRouter key and the signing keys. Calls the strong model. Checks the returned files. Runs Gradle. Signs the APK. Serves the APK to the phone on the home network.

**OpenRouter model.** Owns the conversation about the app. It clarifies, designs, and writes source. A fast coding model is the default. A stronger, more expensive model is called only when a build fails twice. That split is a proposal, not a measured result.

**Local model.** Already running in the house as [home-llm](https://github.com/W1neSkin/home-llm), alias `home-qwen`. It is a Qwen-class model around 27B parameters, quantized at Q3, with a context of 16384 tokens. The weights in use are an abliterated variant, so it will not reliably refuse an unsafe request. Refusal has to live in the PC's own checks.

The local model is not a second designer. It does not ask the product questions. It has three jobs:

1. Before text leaves the house, help the person notice personal data. The person still sees the exact text that will be sent and confirms it. The model does not silently pass or silently delete that text.
2. Turn a messy change request into one clear instruction. The stored spec of the app remains the source of truth, so a bad summary cannot drop an earlier constraint. A request that is already clear skips this step.
3. If OpenRouter cannot be reached and the request is a list, notes, or a timer, offer a plain stock version and say that it is the plain version.

## Where trust sits

- Secrets stay on the PC: the OpenRouter key, signing keys, and `.env`.
- The text of an order, and the source the model writes, leave the house when OpenRouter is called. Provider retention depends on the OpenRouter account and on the model provider. The household has to check that setting before real personal notes are used as sample apps.
- Returned source is untrusted. It may fill only the file slots the shell allows. It may not change Gradle, the manifest, dependencies, or permissions.
- The person confirms install. Android does not allow this product to install an APK silently. Silent install would require device-owner mode or root, which this product will not use.
- A guest on the home Wi-Fi should not be able to pull someone else's generated APK just by guessing a URL. The existing LocAI app serves its own APK without a token. app-on-tap should not copy that choice without a reason. Whether the APK download requires the same bearer token as the order API is open, and it is called out in the plan.

## Decisions already made

These were chosen in conversation. A review should not spend itself renaming the product or moving the build into the cloud.

- The product name is app-on-tap.
- Documents and code in this repository are in English.
- The APK is built on the home PC. OpenRouter returns source. It does not build, and it does not install.
- The strong model clarifies, designs, and writes the source.
- The local model does not run that conversation.
- The local model's jobs are the three listed above.
- The person confirms the system install dialog.
- The model does not write the build files, the manifest, or the permission list.
- The first generated apps have no extra permissions and no network access.
- An update keeps the same `applicationId` and the same signing key, and raises `versionCode`.
- The service is for this household, on the home Wi-Fi, while the PC is on.

## What a review should not assume

- Do not assume a public multi-tenant service, a cloud build fleet, or a store listing.
- Do not assume the phone may call OpenRouter directly.
- Do not assume silent install is acceptable.
- Do not assume the local 27B model can write a correct Android project. It cannot be the author of the source.
