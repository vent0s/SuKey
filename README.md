# SuKey · 素键输入法

**Just type. Nothing more.**

[简体中文](README.zh-CN.md) · [Product roadmap](docs/product/roadmap.md) · [Architecture handbook](docs/visual/architecture.html) · [Upstream research](docs/research/upstream-evaluation.md)

SuKey is an open-source, privacy-first, cross-platform input method that aims to deliver the polished typing experience of mainstream commercial Chinese keyboards, without advertisements, tracking, bloat, or unnecessary services.

**Pre-alpha · Android first.** This repository contains the project foundation and design notes. There is no APK, Android build or selected input engine yet. The other platforms are research targets.

## What typing should feel like

Choose a 26-key or nine-key layout, type a sentence, correct a syllable and keep going. A new user should never have to install a dictionary or edit a configuration file to make that work.

- **Chinese first.** Prioritize sentence conversion, useful candidates, typo recovery and quick access to English, numbers and punctuation.
- **Offline by default.** No account, ad SDK, tracking or server is required for typing. The planned Android build omits the Internet permission. Local learning must be optional and erasable.
- **Useful tools stay close.** Shortcuts, emoji, clipboard controls and appearance settings belong where they help people type. Feeds and promotions have no place on a keyboard.

## Explore the design

Open [the offline handbook](docs/visual/architecture.html) from a local checkout in a browser. It uses only local HTML and CSS with inline scripts. The example walks through typing `nihao`, selecting “你好” and deciding whether the keyboard may learn from it. The handbook and detailed engineering notes are in Chinese.

| Question | Start here |
| --- | --- |
| What would count as a usable first release? | [Vision](docs/product/vision.md) · [Acceptance criteria](docs/product/requirements.md) · [Roadmap](docs/product/roadmap.md) |
| Where will code, layouts and dictionaries live? | [Architecture and ownership](docs/architecture/overview.md) · [Decision records](docs/decisions/README.md) |
| Which existing projects could we build on? | [Six upstreams and three integration paths](docs/research/upstream-evaluation.md) |
| How should we handle private input? | [Privacy commitments](PRIVACY.md) · [Security reporting](SECURITY.md) |

## Contribute

The next decision is how much of an existing Android IME to reuse. Reproducible offline tests, nine-key examples using synthetic text and dictionary provenance are especially helpful. See [Contributing](CONTRIBUTING.md) and the [changelog](CHANGELOG.md). Never share your actual typing history.

## License

Original SuKey code is licensed under the [GNU General Public License version 3 only](LICENSE) (`GPL-3.0-only`), without warranty. Third-party code and assets retain their own terms. See [third-party notices](THIRD_PARTY_NOTICES.md) and [licensing rules](docs/legal/licensing.md).
