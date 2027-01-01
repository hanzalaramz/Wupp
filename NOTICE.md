# Notices

## License

Copyright (c) 2026 Wupp Contributors

Wupp is free software: you can redistribute it and/or modify it under the terms of the GNU General Public License as published by the Free Software Foundation, either version 3 of the License, or (at your option) any later version. It comes without any warranty. See [LICENSE](LICENSE) for the full text.

In short: you may use, study, change and share Wupp. If you share your own version, it has to be under the GPL too, with its source code available.

The Wupp name and logo are not covered by the license (see section 7(e) of the GPL). If you publish a changed version, give it its own name and icon.

### Earlier licenses

- Versions up to commit `731dc6467c0fd0fc217ea1b05afdf4acc2855e1d` were published under the MIT License below. Those copies stay under it, and its notice is kept here.
- Versions from December 7, 2026 until this change were under the PolyForm Strict License 1.0.0.

## MIT License (the first versions)

```
MIT License

Copyright (c) 2026 Wupp Contributors

Permission is hereby granted, free of charge, to any person obtaining a copy
of this software and associated documentation files (the "Software"), to deal
in the Software without restriction, including without limitation the rights
to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
copies of the Software, and to permit persons to whom the Software is
furnished to do so, subject to the following conditions:

The above copyright notice and this permission notice shall be included in all
copies or substantial portions of the Software.

THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
SOFTWARE.
```

## Third-party components

- [whatsapp-rust](https://github.com/oxidezap/whatsapp-rust): MIT License, Copyright (c) 2025 João Lucas de Oliveira Lopes.
- [tinyasr](https://github.com/dkaraush/tinyasr) (`rustbridge/tinyasr`): GNU GPL v3.0 or later, by dkaraush. It turns voice messages into text on the phone. Its language models are under the same license and are downloaded only when you set up transcripts, not shipped. They were trained mostly on [YODAS v3](https://huggingface.co/datasets/espnet/yodas3) (ESPnet, [CC BY 3.0](https://creativecommons.org/licenses/by/3.0/)).
- [Silero VAD](https://github.com/snakers4/silero-vad): MIT License, Copyright (c) 2020-present Silero Team. Downloaded together with the transcript models.
- [AndroidLiquidGlass](https://github.com/Kyant0/AndroidLiquidGlass) (`backdrop`): Apache License 2.0, by Kyant. The press effect and the switch are adapted from its samples, with changes.
- Call sound `fbi_1` (`app/src/main/res/raw/call_emoji_fbi.wav`): [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/) (`attribution_4`). The other call sounds (`buzzer`, `cry`, `fart`, `meow`, `rimshot`) are CC0 / public domain.
- Optional emoji fonts are downloaded only when picked, not shipped: Noto Color Emoji (SIL Open Font License 1.1) and OpenMoji (CC BY-SA 4.0).
- Android, AndroidX, Jetpack Compose, Material 3, Room, Media3, CameraX, Coil and other libraries are used under their own licenses (mostly Apache-2.0).
