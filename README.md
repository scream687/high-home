# High Home

A light home screen for a 1 GB Android car display, with CarPlay up front.
Personal copy based on [Car Home 1.3.0](https://github.com/mrtanmaypandey/car-home/tree/v1.3.0) by Tanmay Pandey (MIT, see LICENSE).
Later versions of Car Home have a licence that doesn't allow changed copies, so nothing here comes from them.

CarPlay itself is a separate app, [DiPlay](https://github.com/shihabal3amri/DiPlay) (GPL-3.0). To move to a newer one, change FILE, SIZE and SHA256 together in `CarPlay.java`.

Settings, Get apps installs [EinkBro](https://github.com/plateaukao/einkbro) (a light browser, GPL-3.0), [NewPipe](https://github.com/TeamNewPipe/NewPipe), [Metrolist](https://github.com/MetrolistGroup/Metrolist), [Auxio](https://github.com/OxygenCobalt/Auxio) (these three GPL-3.0) and [LocalSend](https://github.com/localsend/localsend) (Apache-2.0). They are separate apps, downloaded from their makers. Their versions are fixed in `Get.java`.

- `./build.sh` builds the APK. Keep `~/.android/debug.keystore`: without that key, updates won't install over the old app.
- The car photo (`res/drawable-nodpi/exter.webp`) is by Connect2Sam, Wikimedia Commons, CC BY 3.0: cut out, painted white, plate blanked.
- `./preview.sh` draws every screen at 15 display sizes and checks that all words fit.
- `./test.sh` checks the rules.

## Look and voice (3.0.0)

- Letters: Inter (OFL). Signs: Framework7 Icons (MIT). Apple's own font and symbols are not used, as their licence covers Apple devices only.
- Voice: [TinyASR](https://github.com/dkaraush/tinyasr) (Apache 2.0), with its Hindi and English models, and Silero VAD (MIT). The models were trained mostly on YODAS v3 (CC BY 3.0). They are 67 MB, fetched once after a tap, and checked (`Voice.java`). Then it works offline, only after a tap, in its own process that ends 20 seconds after use (`Ears.java`). Any sentence can be said: Hindi is tried first, then English if that wasn't understood. What a sentence means is in `Meaning.java`.
- The engine is in `voice/`: `voice/src/lib.rs` is ours, `voice/tinyasr/` is an unchanged copy of its source. `./voice/build.sh` rebuilds `lib/`, needed only after a change there. The models and the engine belong together: change both or neither.
- Licence texts are in `licences/`.

## Sportline screen (4.0.0)

The mountain, car and "Sportline" word come from a picture the owner supplied; they are for personal use, not covered by the MIT licence. Album covers and song progress come from the player. "Drive Mode" changes the screen's colours only.

## Needle

When the rules don't understand a sentence, [Needle](https://github.com/cactus-compute/needle) (Apache-2.0), trained for this app, guesses which of 19 commands was meant and High Home asks "Did you mean?". It runs on the display, for one sentence at a time, and keeps nothing. 64-bit displays only. The engine, model and command list are the three `libneedle*.so` files in `lib/arm64-v8a`, named so because Android unpacks only such files.
