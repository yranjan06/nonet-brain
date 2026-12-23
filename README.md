<p align="center">
  <img src="docs/assets/logo/app-icon.svg" width="112" alt="NoNet Brain app icon">
</p>

<h1 align="center">NoNet Brain</h1>

<p align="center">An 8-billion-parameter AI model running on a 6 GB Android phone from 2021.<br>
Everything runs on the phone. Answers in Hindi and English.</p>

<p align="center">
  <a href="../../releases">Download the APK</a> ·
  <a href="https://github.com/yranjan06/ai-for-old-android-phones">Research and measurements</a> ·
  <a href="https://huggingface.co/imranjan/LFM2.5-8B-A1B-LowBitExperts-BudgetPhone-HindiTested-GGUF">Model on Hugging Face</a>
</p>

<table>
  <tr>
    <td align="center"><img src="docs/screenshots/1-home.png" width="250" alt="Home screen"><br><sub>Home: Fast / Smart switch, answer language</sub></td>
    <td align="center"><img src="docs/screenshots/2-fast-english.png" width="250" alt="Fast model answering in English"><br><sub>Fast (350M): 30 tokens/s, first word in 1 s</sub></td>
    <td align="center"><img src="docs/screenshots/3-smart-hindi.png" width="250" alt="Smart model answering in Hindi"><br><sub>Smart (8B) in Hindi: 2.2 tokens/s, 86% of experts found in memory</sub></td>
  </tr>
  <tr>
    <td align="center"><img src="docs/screenshots/4-smart-english.png" width="250" alt="Smart model answering in English while streaming"><br><sub>Smart in English while it writes: each tick is one token, its height the MB read from flash</sub></td>
    <td align="center"><img src="docs/screenshots/5-engine.png" width="250" alt="Engine screen"><br><sub>Engine: speed, flash reads, where each token's time went</sub></td>
    <td align="center"><img src="docs/screenshots/6-models.png" width="250" alt="Models screen"><br><sub>Models: what is on the phone, load and unload</sub></td>
  </tr>
</table>

<sub>Real screens from a Redmi Note 10S. The Hindi answer above gets the monsoon wrong (it blames
"icy Himalayan winds"): the model's Hindi is weaker than its English, see <a href="#limits">Limits</a>.</sub>

---

Most phones people in India actually use have 4–6 GB of RAM. A good language model is bigger than
that. NoNet Brain runs one anyway: the model file sits on the phone's storage, and only the parts each
word needs are read into memory. After the model is downloaded, nothing you type leaves the phone.

It is a fork of [BigMoeOnEdge](https://github.com/Helldez/BigMoeOnEdge), which does the hard part:
streaming a mixture-of-experts model from flash. NoNet Brain is a smaller app on top of it, set up and
measured for one cheap phone.

## Two models

| | **Fast** | **Smart** |
|---|---|---|
| Model | LFM2-350M (Q4_0) | LFM2.5-8B-A1B with low-bit experts |
| Size | 209 MiB, all in memory | 3.9 GiB on storage, 1.5 GiB cache in memory |
| Speed | 30 tokens/s | Hindi 2.2 · English 1.7 tokens/s |
| Words a reader gets | English 25.6 words/s | Hindi 0.8 · English 1.3 words/s |
| First word | 1 s | 11–18 s |
| Loading | ~6 s | ~60 s the first time, ~30 s after |
| Good for | short English questions | Hindi, and answers that need more knowledge |

Measured in the app (version in the screenshots) on a Redmi Note 10S: 6 GB RAM, MediaTek Helio G95
(2 big cores), UFS 2.2 storage, Android 12. The Smart model's speed moves with the phone's flash
speed, which changes from hour to hour on this phone (1.5 to 2.3 tokens/s on the same prompts); the
research repository has the repeated runs.

Hindi gets more tokens per second but fewer words per second: the tokenizer spends about 2.6 tokens
on a Hindi word and 1.3 on an English one. The app shows both numbers for that reason.

## How a model bigger than the free memory runs

The Smart model is a *mixture of experts*: 22 of its layers each hold 32 small expert networks, and
each token uses only 4 of them per layer. So most of the model sits idle at any moment. The engine
keeps the experts used most often in a 1500 MiB cache and reads the others from storage when a
token asks for them. On this phone 84–86% of the experts a token needs are already in memory.

The app's mark is that picture: 16 squares, a few of them in use, one of them live (red).

To fit more experts into the same cache, the Smart model stores its experts in fewer bits (Q3_K for
two of each expert's three matrices, Q4_K for the third). The file is 14% smaller than the official
4-bit file and runs about 1.5–1.6× as fast on this phone, with no measurable quality loss on held-out
English, Hindi and Hinglish text. The method and all numbers are in the
[research repository](https://github.com/yranjan06/ai-for-old-android-phones); the file is on
[Hugging Face](https://huggingface.co/imranjan/LFM2.5-8B-A1B-LowBitExperts-BudgetPhone-HindiTested-GGUF).

## What the app does

- **Chat.** A switch between Fast and Smart, and the answer language (हिंदी, Hinglish, English). A
  chat keeps one model and one language: changing either starts a new chat, so the model never has to
  re-read a long conversation under a new instruction (on the 8B model that took minutes and looked
  like a freeze).
- **Live panel.** Tokens per second, the share of experts found in memory, and a tick per token whose
  height is how much it read from flash.
- **Engine.** Where each token's time went (computing, waiting for storage, managing the cache), and a
  table per model and language: tokens/s, words/s, tokens per word, cache, first word. Every figure
  was measured on the phone it is shown on.
- **Models.** Download from Hugging Face (pinned to a commit and checked by SHA-256), load, unload,
  delete.

Changes from BigMoeOnEdge: a new look (cream paper, ink, one red), the name and icon, its own app id
(`io.nonetbrain.app`), three screens instead of the full engine console, thinking off by default,
engine threads pinned to the two big cores (on this phone that alone took Fast from ~22 to ~38
tokens/s in a quick test), answers capped at 1024 tokens, the storage measurement kept between
model loads, and answers rendered as formatted text while they stream. The commit history has the
details.

## Install

1. Download the APK from [Releases](../../releases) on the phone (arm64, Android 10 or newer).
2. Open it from the phone's file manager. Android asks once to allow installs from that app. On MIUI,
   `adb install` is blocked, but opening the APK from the File Manager works.
3. In the app, open **Models** and download Fast (209 MiB) or Smart (3.9 GiB, needs about 4 GB of free
   storage and a 6 GB RAM phone). After that the app needs no internet.

The current APK is a **test build** with a debug signature. To install a newer test build, uninstall
the old one first (this also removes downloaded models). A stable signature comes with the first
regular release.

## Limits

- **Hindi facts.** The 8B model was not trained with Hindi as one of its languages. Its Hindi is
  fluent but less reliable than its English: in a 40-question test it got 8/8 in English, 14/20 in
  Hindi. Check facts it gives in Hindi.
- **Hinglish.** Asked to answer in Hinglish (Hindi in Roman letters), it mostly answers in English.
  This is a model limit; prompts that forced it harder made answers worse.
- **Fast in Hindi.** The 350M model writes poor Hindi; the app says so when you pick that pair.
- **Slow first word on Smart.** The first word takes 11–18 s, because the prompt has to pass through
  every layer while experts are read from storage.
- **One phone.** All numbers come from one Redmi Note 10S. Other phones will differ, mostly with
  their storage speed.

## Build

The same as BigMoeOnEdge: see [README.bigmoeonedge.md](README.bigmoeonedge.md) and
[examples/android/README.md](examples/android/README.md). In this repository the `app-check`
workflow compiles and tests the Kotlin on every push, and the `ci` workflow (Actions → ci → Run
workflow) builds the APK.

## How this was built

I am building this app with the help of an AI coding agent. The agent wrote much of the code this fork
adds or changes; I decide what the app should do and how it should look, and I test it on my own phone.
The engine underneath is BigMoeOnEdge's work, see the credits below. If something is wrong, please open
an issue.

## Credits and licence

- **Engine:** [BigMoeOnEdge](https://github.com/Helldez/BigMoeOnEdge) by Helldez, Apache-2.0. Its
  own README is kept here as [README.bigmoeonedge.md](README.bigmoeonedge.md).
- **Inference:** [llama.cpp](https://github.com/ggml-org/llama.cpp), MIT.
- **Models:** LFM2.5-8B-A1B and LFM2-350M by [Liquid AI](https://huggingface.co/LiquidAI), under the
  LFM Open License v1.0. They are not in this repository; the app downloads them. The Smart model is a
  modified (re-quantized) version of LFM2.5-8B-A1B.
- **Fonts:** Mukta, IBM Plex Mono and Space Grotesk, under the SIL Open Font License.

NoNet Brain is an independent project. It is not affiliated with Liquid AI or with the BigMoeOnEdge
project. This repository is under the Apache License 2.0, like the project it is forked from.
