# Car Home CarPlay

A light home screen for a 1 GB Android car display, with CarPlay up front.
Personal copy based on [Car Home 1.3.0](https://github.com/mrtanmaypandey/car-home/tree/v1.3.0) by Tanmay Pandey (MIT, see LICENSE).
Later versions of Car Home have a licence that doesn't allow changed copies, so nothing here comes from them.

CarPlay itself is a separate app, [DiPlay](https://github.com/shihabal3amri/DiPlay) (GPL-3.0). To move to a newer one, change FILE, SIZE and SHA256 together in `CarPlay.java`.

- `./build.sh` builds the APK. Keep `~/.android/debug.keystore`: without that key, updates won't install over the old app.
- The car photo (`res/drawable-nodpi/exter.webp`) is by Connect2Sam, Wikimedia Commons, CC BY 3.0: cut out, painted white, plate blanked.
- `./preview.sh` draws every screen at 15 display sizes and checks that all words fit.
- `./test.sh` checks the rules.
