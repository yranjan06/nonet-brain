<p align="center">
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="docs/assets/logo/icon-ink.svg">
    <img src="docs/assets/logo/icon.svg" width="96" alt="NoNet Brain">
  </picture>
</p>

<h1 align="center">NoNet Brain</h1>

<p align="center">An 8-billion-parameter AI that runs on a 6 GB Android phone, with the internet switched off.<br>
Hindi, Hinglish and English.</p>

---

Most phones that people in India actually use have 4–6 GB of RAM. A good language model is bigger
than that. NoNet Brain runs one anyway: the whole model sits on the phone's storage, and only the
parts each word needs are read into memory. Nothing you type leaves the phone.

It is a fork of [BigMoeOnEdge](https://github.com/Helldez/BigMoeOnEdge), which does the hard part:
streaming a mixture-of-experts model from flash. NoNet Brain is the phone app on top, set up for one
cheap phone and three languages.

## Two modes

| | **Fast** | **Smart** |
|---|---|---|
| Model | LFM2-350M | LFM2.5-8B-A1B, experts in 3–4 bits |
| Size | 219 MB | 3958 MiB, on storage |
| Speed | ~39 tokens/s | Hindi 2.5 · English 1.9–2.1 · Hinglish 1.8 tokens/s |
| First word | – | ~27 s |
| Good for | short questions, quick replies | answers that need thinking |

Measured on a 2021 phone: 6 GB RAM, MediaTek Helio G95 (2 big cores), UFS 2.2 storage, Android 12.
Smart mode keeps a 1500 MiB cache of experts in memory. Quality and the full method will be
published with the research write-up.

## How a model bigger than RAM runs

The Smart model is a *mixture of experts*: 22 layers, each with 32 small expert networks, and every
word uses only 4 of them per layer. So most of the model is idle at any moment. The engine keeps the
experts that are used often in memory and reads the others from storage when a word asks for them.
The app's mark is that picture: 16 squares, 4 of them in use.

To make more experts fit the same cache, the Smart model's experts are stored in fewer bits (Q3_K for
two of each expert's three matrices, Q4_K for the third). The file is 14% smaller, and on this phone it
runs 1.3–2.1× as fast as the official 4-bit file (most prompts about 1.8×).

## What this fork changes

- The look: an e-paper style, one ink on a paper ground, square corners.
- The name, the mark and the app icon. Its own app id (`io.nonetbrain.app`), so it installs beside
  BigMoeOnEdge instead of over it.
- The model list: Fast and Smart only.
- Thinking is off by default. On a phone this size, a thinking span delays the answer by a minute or more.

Coming next: a language switch for the answers (Hindi, Hinglish, English) that also shows the speed
and cache numbers of each language separately, the Smart model download, and a live view of which
experts are in memory. The screens themselves stay in English.

## Install

APKs will be on the [Releases](../../releases) page. Android may ask once to allow installs from your
file manager or browser. On MIUI, installing over USB with `adb install` is blocked; opening the APK
from the phone's File Manager works.

## Build

The same as BigMoeOnEdge: see [README.bigmoeonedge.md](README.bigmoeonedge.md) and
[examples/android/README.md](examples/android/README.md). This repository's CI builds the debug APK
when the `ci` workflow is run by hand (Actions → ci → Run workflow).

## Credits and licence

- **Engine:** [BigMoeOnEdge](https://github.com/Helldez/BigMoeOnEdge) by Helldez, Apache-2.0. Its
  own README is kept here as [README.bigmoeonedge.md](README.bigmoeonedge.md).
- **Inference:** [llama.cpp](https://github.com/ggml-org/llama.cpp), MIT.
- **Models:** LFM2.5-8B-A1B and LFM2-350M by [Liquid AI](https://huggingface.co/LiquidAI), under the
  LFM Open License v1.0. They are not in this repository; the app downloads them. The Smart model
  is a modified (re-quantized) version of LFM2.5-8B-A1B.
- **Fonts:** Onest, JetBrains Mono and Doto, under the SIL Open Font License.

NoNet Brain is an independent project. It is not affiliated with Liquid AI or with the BigMoeOnEdge
project. This repository is under the Apache License 2.0, like the project it is forked from; the
changes are listed above and in the commit history.
