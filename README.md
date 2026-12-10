# app-on-tap

One household. One computer. A small Android app, made when you ask for it.

You describe it on your phone. The computer asks a model for three looks of *that* app, you pick one, and a signed icon appears on the launcher. The finished app does not go to a store and does not use the network. What you type into it stays on the phone. The phone never holds the signing key and never calls the model.

"On tap" means the app is prepared when ordered. A tap is also what you do next.

Two different jobs:

- **A new app** is a choice. You swipe through three looks, mark one, and can ask for three more of the same app.
- **A change** is a fix. Continue opens the screen you already shipped. You write what is wrong. The computer edits that one design and updates the same package. It does not draw three new looks.

## What it looks like

The order app is **App Builder**. Two tabs: the apps already made, and a new description.

List is a compact row. Cards put a larger piece of the first screen on top, with a gap between them. The time under the name is the last build. Anything not on the phone is marked and can be installed again from the copy the computer kept.

| List | Cards | A generated app |
| --- | --- | --- |
| <img src="docs/screenshots/list.jpg" width="180" alt="Apps as a list"> | <img src="docs/screenshots/cards.jpg" width="180" alt="Apps as cards"> | <img src="docs/screenshots/notepad.jpg" width="180" alt="A generated notepad"> |

The notepad above is one the house ordered. The notes on its first screen are sample text from the model, not anyone's real list.

## One order

1. On the phone, on the home Wi-Fi, you describe the app. The phone adds its own facts: maker, model, Android version, and the screen size in CSS pixels. You do not type those.
2. The computer calls [OpenRouter](https://openrouter.ai) once. The model is Claude Sonnet. It returns three HTML pages for that request, plus short launcher names in the language you used.
3. You swipe between the looks, inside a phone frame. A heart marks the one you like. The field under it is "What should change?" and asks for three more looks of this same app. The name and the icon color can be changed before the build.
4. Build does not call the model. The computer checks the page, signs an APK with the house key, and the phone opens the system install dialog.
5. Continue, Delete, and Share sit on each app in the list. Continue is the fix described above. Delete removes the computer's copy and leaves the icon on the phone until you remove it there. Share sends the APK through the phone's share sheet. The person who receives it installs it like any other file. An update from this house replaces their copy only if it was signed with the same key.

While looks are being drawn, one screen becomes three. While an existing app is being fixed, an arrow drops into the phone and the line says "Fixing the app". A failed build stops that picture and says what happened in one sentence.

## What the page can use

One WebView. One page. One JSON file, through `Tap.load` and `Tap.save`. The page cannot open a link or load a remote image.

If the page calls a phone ability, the build turns that ability on. Nobody marks the order by hand.

- `Tap.photos()` and `Tap.photo(id)` read pictures already on the phone. The first open asks for permission.
- A file input opens the system picker.
- `Tap.share(text)` and `Tap.copy(text)` share or copy text inside the app. Sharing the APK itself is the Share button in App Builder, not these calls.

The model does not touch Gradle, the manifest, or the package name. A page that uses the hardware pixel width as a CSS width is rejected.

## The two machines

| | Phone | Computer |
| --- | --- | --- |
| Holds | App Builder, and the apps it installed | The OpenRouter key, the signing key, the pages |
| Talks to | The computer, over the home Wi-Fi | OpenRouter, then the phone |
| Cable | Not required. Unplugging USB does not stop an order | Serves on port 8770 |

The cable is only for installing App Builder itself from this repo. After that, orders travel on the Wi-Fi.

## Run it

Secrets stay in `.env`, which git ignores: `OPENROUTER_API_KEY`, `HOUSE_KEY_PASSWORD`, `ORDER_TOKEN`. Copy the keystore and that password off the computer before the first install. A lost key means Android will not accept an update.

```
powershell -File scripts\order-server.ps1
powershell -File scripts\build-order-app.ps1
```

The server listens on `0.0.0.0:8770`. One order at a time. The order app is `tap.home.order`. A generated app is `tap.home.<slug>`.

## Not this

A public app store, accounts, payments, contacts, or SMS. Data typed into a generated app is not sent to the computer or to the model.

## Earlier notes

[Idea](docs/idea.md) and [plan](docs/plan.md) are the proposal this was built from. The review that changed them is [review-claude.md](docs/review-claude.md). Where they disagree with this page, the running code wins.
