# Contributing to Wupp

Thanks for helping out. [Wupp](README.md) is a free Android companion app for WhatsApp, written in Kotlin and Jetpack Compose on top of a Rust bridge to [`whatsapp-rust`](https://github.com/oxidezap/whatsapp-rust).

## Reporting issues and requesting features

- **Questions, setup help, and open ideas:** Use [GitHub Discussions](https://github.com/hanzalaramz/Wupp/discussions) (`Q&A`, `Ideas`, `General`, or `Show and tell`).
- **Bugs and confirmed feature requests:** File an issue from inside Wupp (**Settings > Updates & GitHub Support**) or through the GitHub issue forms. Include your Wupp version, Android version, device model, and steps to reproduce when reporting a bug.

## Pull requests

1. Fork the repository and create a branch from `main`, for example `fix/delivery-ticks` or `feat/voice-waveform`.
2. Build and check the Rust bridge before committing bridge changes:
   ```bash
   cd rustbridge && cargo check --lib
   ```
3. Do not alter Room `@Entity` definitions without handling the database version and migration path.
4. Keep keystores (`*.jks`, `*.keystore`), `local.properties`, compiled native libraries (`app/src/main/jniLibs/`, `*.so`), and `.apk` or `.xapk` files out of Git.
5. Open your pull request against `main` and attach before/after screenshots if you changed the UI.

## Licensing of contributions

Wupp is licensed under the [PolyForm Strict License 1.0.0](LICENSE). By sending a pull request, you confirm that you wrote the change (or have the right to submit it) and you grant the Wupp maintainers a perpetual, worldwide, royalty-free license to use, change and distribute it as part of Wupp under Wupp's license, including any future license. Forking on GitHub to prepare a pull request is fine; publishing your own build of Wupp is not.
