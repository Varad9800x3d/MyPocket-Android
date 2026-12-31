# My Pocket

A small Android tracker for your pocket balance, the things you could sell, and your net worth. It works offline, except for the price check.

![Screenshot with sample data](screenshot.png)

## Build the APK on GitHub
1. Put everything in this folder into your repository, **including the hidden `.github` folder**.
2. Open the repository's **Actions** tab, pick **Android APK**, and wait for the run to finish. It also runs on every push, and has a **Run workflow** button.
3. Open the finished run and download **MyPocket-apk** under **Artifacts**. It is a zip with `MyPocket.apk` inside.

## Install
Copy `MyPocket.apk` to your phone and open it. Android asks you to allow installs from the app you opened it with. It needs Android 8 or newer.

### Keep one signing key, so updates install over the old app
Android only updates an app when the new APK is signed with the same key. Without your own key, each run signs with a new throwaway key: the next APK will not install over the last one, and you would have to **Back up**, uninstall and install again.

To fix that once, open **Settings > Secrets and variables > Actions** in your repository and add two secrets:

- `SIGNING_KEYSTORE_BASE64`: your keystore file, base64 encoded
- `SIGNING_PASSWORD`: its password

The key's alias must be `mypocket`. To make one (needs Java):

    keytool -genkeypair -keystore mypocket.jks -alias mypocket -keyalg RSA -keysize 2048 -validity 10000
    base64 -w0 mypocket.jks

Use the same password for the store and the key. Keep the file and password private and never commit them.

## Moving from the Windows version
In the Windows app press **Back up**, send the file to your phone, then press **Restore** in this app. Items, pictures and history come across.

## Features
- Pocket balance with money in, spend and set balance
- Inventory with your own price guess for each item
- Sell an item to move its money into your balance
- Net worth and a graph of how it changes over time, in five styles
- Undo, search, backup and restore
- Price check: what an item costs new, second hand and refurbished in your country
- A picture for any item, from the camera or your gallery
- 66 stickers for items without a picture, chosen automatically from the name when possible
- Four themes, picked on the Settings page: Default, List, Blocks (square slots) and Loot (value-graded cards)
- Four menu layouts: top bar, sliding sidebar, bottom taskbar and floating dock
- Delete all data from the Settings page

## Your data
Everything is kept in the app's private storage on your phone. Uninstalling the app, or clearing its storage, deletes it, and Android's cloud backup is switched off, so use **Back up** now and then. The backup file holds your items, history and pictures.

## Pictures and camera
In **Add item** or **Edit**, press **Choose picture**, or **Take photo**, then **Capture**, then **Use photo**. Android asks once for permission to use the camera. The camera is on only while that window is open. Pictures are shrunk to 640 pixels before saving.

If the camera is blocked, allow it in your phone's **Settings > Apps > My Pocket > Permissions**.

## Stickers
An item without a picture gets a sticker if its name gives a clear clue: "Sony WH-1000XM4" gets headphones, "Money plant" a potted plant. Accessories such as "iPhone case" get none. In **Add item** or **Edit**, press **Choose sticker** to pick another, choose **No sticker**, or go back to **Automatic**.

## Menu layouts
Pick one under **Menu layout** on the Settings page. On a phone the sidebar is a slim strip of icons; its bottom button slides it open and shut.

## Graph
- **Style:** line, area, steps, bars or candles.
- **Updates:** a new point every transaction, day, week, month or year.
- **Show:** net worth, pocket balance, items value, or net worth with pocket (not for candles).

A candle opens where the period before closed. Hollow means up and solid means down, and the candle scale does not start at zero.

## Price check
Press **Check price** next to an item, or **Check a price** for anything else. No account or API key is needed.

The app reads these sites directly:

| Where you are | New | Second hand | Refurbished |
|---|---|---|---|
| India | amazon.in | olx.in | cashify.in |
| United States, United Kingdom, Canada, Australia, Germany, France, Spain, Italy, Netherlands, Ireland | your country's Amazon | your country's eBay | your country's eBay |

The country is guessed from your time zone and you can change it. It drops accessories, other models, EMIs, discounts and crossed-out prices. The typical price is the middle value of what is left. Treat it as a guide and check the links.

### When a site cannot be read
Shops may refuse programs, show a "are you a robot" page, or change their page design. The app follows each site's `robots.txt`, names itself honestly and does not try to get around a refusal. It then searches DuckDuckGo (or Bing) for that same site's listings, and the column says so. You can always open the shop yourself from the link under each column.

Amazon's and eBay's terms of use do not allow automated tools without permission, OLX India has gone to court over scraping, and other sites may have similar terms. Decide for yourself whether to use this feature, especially if you share the app. For wider or commercial use, look at the shops' official APIs, which need an account.

Privacy: the item name is sent to the shops above and, when one cannot be read, to the search site. Those sites see your internet address. Your balance, notes and inventory are not sent.

### Optional local AI model
The price check works without any AI model. If Ollama or llama.cpp's `llama-server` is running on the phone itself (for instance inside Termux) with a small model of about 1B parameters or less, the app also asks it to reject wrong listings. Listing titles and the item name then go to that program.

## How it is put together
| Part | Where |
|---|---|
| The screens (HTML, CSS, JavaScript) | `app/src/main/assets` |
| Saving, pictures and the price check (Kotlin) | `app/src/main/kotlin` |
| Tests | `app/src/test/kotlin` |
| The build | `.github/workflows/android.yml` |

The screens run in an Android web view and talk to a small server inside the app. It listens only on the phone itself and answers only the app's own window.

To build on a computer instead, open the folder in Android Studio, or run `gradle assembleRelease` with Gradle 8.14 and JDK 17.

THIS PROJECT'S CODE WAS GENERATED BY AI!!!!
