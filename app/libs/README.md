# Native libXray dependency

The Android AAR is built by `.github/workflows/android-ci.yml` from the official
XTLS/libXray source pinned to the published tag `v26.11.9`. The workflow verifies
that the tag resolves to the expected commit prefix `5a0f7d8` before building.
It uses the upstream `python3 build/main.py android` script and copies the resulting
`libXray.aar` here before Gradle compilation.

Do not commit a locally modified or independently built Go runtime into this
app. Load exactly one libXray Go runtime in the Android app process. The
concrete Kotlin adapter must be compiled against the generated AAR's actual
binding API, not guessed from method names.
