# app-on-tap

A household that can order a small Android app the way you order a coffee.

You describe it on your own phone. The computer in the house asks a model for three looks of *that* app, you pick one, and a signed app appears on the launcher. It does not go to a store. It does not phone home. The notes you type into it stay on the phone.

"On tap" means the app is made when you ask. A tap is also what you do next.

## What it looks like

The order app is **App Builder**. Two tabs: the apps already made, and a new description.

The list is a row. Cards put a larger piece of the first screen on top. Anything not installed is marked, and can be put back from the copy the computer kept.

![Apps as a list](docs/screenshots/list.png)

![Apps as cards](docs/screenshots/cards.png)

A generated app is its own icon. This one is a dark notepad the house ordered. The three notes on the first screen are sample text from the model, not anyone's real list.

![A generated notepad](docs/screenshots/notepad.png)

## One order

1. On the phone, on the home Wi-Fi, you describe the app. The phone adds its own facts: maker, model, Android version, and the screen size in CSS pixels. You do not type those.
2. The computer calls [OpenRouter](https://openrouter.ai) once. The model is Claude Sonnet. It returns three HTML pages for that request, plus short launcher names in the language you used.
3. You swipe between the looks, inside a phone frame. A heart marks the one you like. The field under it is "What should change?" — another round of three looks, still of this app. The name and the icon color can be changed before the build.
4. Build does not call the model. The computer checks the page, signs an APK with the house key, and the phone opens the system install dialog.
5. Later you can keep working on that same app. Continue sends a change, you pick a new look, and the next build keeps the package name and raises the version. Delete removes the computer's copy. The icon already on the phone stays until you remove it there.

While the computer is drawing looks, one screen becomes three. While it is building, an arrow drops into the phone. If the build fails, that picture stops and the looks come back with a sentence, not a raw log.

## What a generated app is

One WebView. One page. One JSON file, through `Tap.load` and `Tap.save`. No permissions. No network. The page cannot open a link or load a remote image. The shell refuses anything that is not its own origin.

The model does not touch Gradle, the manifest, or the package name. A page that uses the hardware pixel width as a CSS width is rejected: on this phone that mistake makes the whole screen look huge and cropped.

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

A single page, with no model call:

```
powershell -File scripts\build-app.ps1 -OrderFile orders\list.properties
```

## Not this

A public app store, accounts, payments, cameras, contacts, SMS, or a page that picks its own permissions. The first apps do not post notifications. Data typed into a generated app is not sent to the computer or to the model.

## Earlier notes

[Idea](docs/idea.md) and [plan](docs/plan.md) are the proposal this was built from. The review that changed them is [review-claude.md](docs/review-claude.md). Where they disagree with this page, the running code wins.
