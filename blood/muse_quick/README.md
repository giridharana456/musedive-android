# muse_quick (Blood helper)

A tiny [Blood](https://github.com/anomalyco/blood) package that keeps Muse's spoken answers quick to read: it returns the first N sentences of a reply. Built and tested with Blood 0.0.28.

    blood check .
    blood test .
    blood run . -- "One sentence. Another one. And a third."

Blood (early pre-alpha) compiles to native code and WebAssembly but has no Android target yet, so the MuseDive Android app itself stays in Kotlin; this helper is standalone.
