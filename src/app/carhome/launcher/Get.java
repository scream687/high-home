package app.carhome.launcher;

import android.os.Build;

/** Free apps the driver can add from Settings. Each is one exact file from its makers' own GitHub page, so a changed file is refused. */
final class Get {
    static final int PKG = 0, NAME = 1, ABOUT = 2, FILE = 3, SIZE = 4, SHA256 = 5;
    /** LocalSend has a file for each kind of processor. */
    private static final String[]
        ARM64 = {"org.localsend.localsend_app", "LocalSend", "Send files from your phone, 47 MB", "https://github.com/localsend/localsend/releases/download/v1.19.1/LocalSend-1.19.1-android-arm64v8.apk", "46890169", "9e392521bab55d38a893b506da66700a5712b874fea63182932ed0b8aa8ccf2d"},
        ARM32 = {"org.localsend.localsend_app", "LocalSend", "Send files from your phone, 40 MB", "https://github.com/localsend/localsend/releases/download/v1.19.1/LocalSend-1.19.1-android-arm32v7.apk", "39654267", "a58b36731b6a93b33c25519dfc3843b30a6c84ea49c0867f4fbfde759e122354"},
        X64 = {"org.localsend.localsend_app", "LocalSend", "Send files from your phone, 49 MB", "https://github.com/localsend/localsend/releases/download/v1.19.1/LocalSend-1.19.1-android-x64.apk", "49180014", "137205a00e0b4fe73886f6e1e4bbb5d5569786020f042568e0df0a541f69631a"};

    static final String[][] ALL = {
        {"org.schabi.newpipe", "NewPipe", "Videos from YouTube, 17 MB", "https://github.com/TeamNewPipe/NewPipe/releases/download/v0.29.3/NewPipe_v0.29.3.apk", "16980865", "0ab2b9b5103bd3173cb4540f9a2fe660d93a44ac17254e7d13b26d1d8f012192"},
        {"com.metrolist.music", "Metrolist", "Music from YouTube Music, 16 MB", "https://github.com/MetrolistGroup/Metrolist/releases/download/v14.2.1/Metrolist-foss.apk", "16269560", "735c8e2a42b49a667c2a3d45b09916b2fe0cb7a69070681a2939414c45707db5"},
        {"org.oxycblt.auxio", "Auxio", "Plays songs on this display or USB, 11 MB", "https://github.com/OxygenCobalt/Auxio/releases/download/v4.1.5/Auxio_v4.1.5.apk", "11149659", "ec3ec539aaac978283d3512af01ce26276959e75e831666231070ce9eb8a7b72"},
        localSend(Build.SUPPORTED_ABIS),
    };

    private Get() {}

    /** The first kind Android lists is the one it likes best. */
    static String[] localSend(String[] abis) {
        if (abis != null) for (String abi : abis) { // Null only in the layout check, which has no Android.
            if (abi.equals("arm64-v8a")) return ARM64;
            if (abi.equals("x86_64")) return X64;
            if (abi.equals("armeabi-v7a")) return ARM32;
        }
        return ARM32;
    }
}
