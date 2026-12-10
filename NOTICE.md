# Notice

RiseAndAaaaaaagh! — Copyright (C) 2026 Kirill Semenchenko

This program is free software: you can redistribute it and/or modify it under the terms of the
GNU General Public License as published by the Free Software Foundation, either version 3 of the
License, or (at your option) any later version. It is distributed WITHOUT ANY WARRANTY; see
[LICENSE](LICENSE) for details.

## Bundled assets

| Asset | Author | Licence |
|---|---|---|
| `app/src/main/res/raw/klaxon.ogg`, `beeps.ogg`, `dawn.ogg` | synthesised by `tools/gen_sounds.py` | GPL-3.0, as the code |
| `app/src/main/res/raw/rise_and_shine.ogg` — "Rise and Shine" | Kirill Semenchenko, generated with Suno on a paid plan (commercial rights), 2026-09-28 | GPL-3.0, as the code |
| `app/src/main/res/font/unbounded.ttf` — Unbounded | The Unbounded Project Authors | SIL Open Font License 1.1, see [OFL-Unbounded.txt](OFL-Unbounded.txt) |
| Store art in `fastlane/metadata/android/*/images/` | rendered by `tools/gen_store_art.py` | GPL-3.0, as the code |
| `app/src/main/assets/mobilenet_v3_small.tflite` — MobileNetV3-small image embedder | Google (MediaPipe models) | Apache License 2.0 |

## Libraries

All dependencies are open source: AndroidX (Jetpack Compose, Room, DataStore, CameraX, Navigation,
AppCompat, Print, Media3 ExoPlayer) and Kotlin coroutines under the Apache License 2.0, ZXing core under the Apache
License 2.0, MediaPipe Tasks Vision (with TensorFlow Lite, Protobuf, Guava, Flogger and
datatransport) under the Apache License 2.0. No proprietary SDKs, no Google Play services.
MediaPipe's usage statistics are switched off in the manifest; see [PRIVACY.md](PRIVACY.md).

Station search uses the open [radio-browser.info](https://www.radio-browser.info) directory.
