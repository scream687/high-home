# Car Home CarPlay

A light home screen for a 1 GB Android car display, with CarPlay up front.
Personal copy based on [Car Home 1.3.0](https://github.com/mrtanmaypandey/car-home/tree/v1.3.0) by Tanmay Pandey (MIT, see LICENSE).
Later versions of Car Home have a licence that doesn't allow changed copies, so nothing here comes from them.

CarPlay itself is a separate app, [DiPlay](https://github.com/shihabal3amri/DiPlay) (GPL-3.0). To move to a newer one, change FILE, SIZE and SHA256 together in `CarPlay.java`.

Settings, Get apps installs [NewPipe](https://github.com/TeamNewPipe/NewPipe), [Metrolist](https://github.com/MetrolistGroup/Metrolist), [Auxio](https://github.com/OxygenCobalt/Auxio) (all GPL-3.0) and [LocalSend](https://github.com/localsend/localsend) (Apache-2.0). They are separate apps, downloaded from their makers. Their versions are fixed in `Get.java`.

- `./build.sh` builds the APK. Keep `~/.android/debug.keystore`: without that key, updates won't install over the old app.
- The car photo (`res/drawable-nodpi/exter.webp`) is by Connect2Sam, Wikimedia Commons, CC BY 3.0: cut out, painted white, plate blanked.
- `./preview.sh` draws every screen at 15 display sizes and checks that all words fit.
- `./test.sh` checks the rules.

## Look and voice (3.0.0)

- Letters: Inter (OFL). Signs: Framework7 Icons (MIT). Apple's own font and symbols are not used, as their licence covers Apple devices only.
- Voice: Vosk 0.3.75 with `vosk-model-small-en-in-0.4`, and JNA 5.18.1 (all Apache 2.0). The model (38 MB) is fetched once from alphacephei.com, after a tap, and checked (`Voice.java`). Then it works offline, only after a tap, in its own process that ends 45 seconds after use (`Ears.java`). What can be said is in `Orders.java`.
- Licence texts are in `licences/`.

## Sportline screen (4.0.0)

The mountain, car and "Sportline" word come from a picture the owner supplied; they are for personal use, not covered by the MIT licence. Album covers and song progress come from the player. "Drive Mode" changes the screen's colours only.
