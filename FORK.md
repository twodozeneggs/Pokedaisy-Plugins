# PokeDaisy Plugins

**Based on PokeDaisy by Lidor Itzhari - https://pokedaisy.com**

This repository is a fork of [PokeDaisy](https://gitlab.com/pokedaisy/pokedaisy)
(upstream `main` at `f12f7b92`, just after v1.7.0), with its full history kept.
It is free software under the GNU GPL v3 with the additional term in
[NOTICE](NOTICE): the attribution line above must stay in this file, the
README, and the app's credits / about screen. Everything added here is GPL-3
too, and the source of any APK built from it must stay public.

## What this fork adds

A small, compile-time plugin point for PokeDaisy's save tools, so extra tools
(for example a cross-game Pokémon converter) can live in their own module and
show up next to SAVE EDITOR, TRADE SAVES, PAL PARK and POKé TRANSFER, while the
upstream files stay almost untouched and easy to rebase.

Plugins never write a save directly. Every write goes through upstream's
`SaveEditFiles` (backup, staged write, read-back check), and a plugin that
can't read a save opens it read-only.

## Building an APK

Needs JDK 17, the Android SDK (platform 34), NDK `28.2.13676358` and CMake
`3.22.1`, and the git submodules:

```sh
git -c submodule.third_party/azahar.update=none submodule update --init --recursive
./gradlew :app:assembleDev -Ppokedaisy.n3ds=false
# APK: app/build/outputs/apk/dev/app-dev.apk
```

The `dev` build installs **beside** the normal PokeDaisy app (package
`com.pokedaisy.app.dev`, named "PokeDaisy Dev"), with its own data folder,
so it never touches the real app's games or saves. Copy a save in by hand when
you want to try a plugin on it.

GitHub Actions builds the same APK on every push to `main` (workflow
"Fork APK"), and keeps it as a downloadable artifact for 14 days.

## Keeping up with upstream

```sh
git remote add upstream https://gitlab.com/pokedaisy/pokedaisy.git
git fetch upstream
git merge upstream/main
```
