# Offline Mesh Chat

A minimal Android chat app that needs **no internet, no cell signal, and no data plan** to work.
It talks phone-to-phone over Bluetooth / BLE / Wi-Fi Direct (via Android's Nearby Connections
API) and relays messages through other nearby phones, so people slightly out of your direct
radio range can still get the message.

## How it works

- Every phone running the app simultaneously **advertises** itself and **discovers** others
  nearby, then auto-connects — no pairing code needed.
- Messages are sent as raw bytes directly between devices' radios (`MeshManager.kt`).
- Each message carries a unique ID and a "hops remaining" counter (TTL). When your phone gets
  a message it hasn't seen before, it shows it *and* forwards it to every other phone it's
  connected to (except whoever just sent it). That's what makes it a **mesh** — a message can
  hop: Phone A → Phone B → Phone C, even if A and C are never in range of each other.
- There is no server, no account, and the manifest deliberately has no `INTERNET` permission.

## Opening and running it

1. Install [Android Studio](https://developer.android.com/studio).
2. `File > Open`, select the unzipped `OfflineMeshChat` folder.
3. Let Gradle sync (Android Studio will offer to generate the Gradle wrapper files
   automatically the first time — accept that).
4. You need **two or more physical Android phones** (API 23+) with Bluetooth and Wi-Fi turned
   on — the emulator can't do real Bluetooth/Wi-Fi Direct, so this won't demo in a simulator.
5. Run the app on each phone (USB debugging, one at a time, or build an APK via
   `Build > Build Bundle(s)/APK(s) > Build APK(s)` and sideload it).
6. Grant the nearby-devices/Bluetooth permission prompt on each phone. They should find each
   other within a few seconds and you can start typing.

## Realistic limitations (worth knowing before you rely on this)

- **Range**: roughly 10–30m for Bluetooth, up to ~100m outdoors for Wi-Fi Direct — walls and
  obstacles cut this down a lot.
- **No security/authentication**: any phone with the app running nearby auto-joins the mesh
  and can read messages. Fine for a casual local group chat; not fine for anything sensitive.
  For real privacy you'd want to add end-to-end encryption (e.g., a shared passphrase deriving
  an AES key) before trusting this with anything private.
- **No persistence**: messages live only in memory while the app is open; closing the app
  clears history. Adding a local database (Room) is a natural next step.
- **No offline "store and forward"**: if someone's phone is off or out of range when a message
  is sent, they won't get it later — the relay only works for phones connected *right now*.
  Apps like Bridgefy/Briar add store-and-forward queues for this; it's a good v2 feature here.
- **Battery use**: constantly advertising + scanning is heavier on battery than normal Wi-Fi/BT
  use.

## Natural next steps

- Add a passphrase-derived encryption layer so only people who know the passphrase can read
  messages.
- Persist chat history locally with Room.
- Add store-and-forward so offline peers get missed messages once they reconnect.
- Show peer nicknames/avatars and a "who's connected" list.

If you want something battle-tested rather than building from scratch, **Briar** is a mature
open-source Android messenger that does offline Bluetooth/Wi-Fi/Tor messaging and is worth
looking at for comparison or inspiration.
