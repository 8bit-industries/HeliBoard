# ⌨️ HeliBoard

HeliBoard is a privacy-conscious and customizable open-source keyboard, based
on AOSP / OpenBoard. It does not use the internet permission, and thus is 100%
offline.

[![Get it on F-Droid](https://fdroid.gitlab.io/artwork/badge/get-it-on.png)](https://f-droid.org/packages/helium314.keyboard/)
[![Get APK from GitHub](https://user-images.githubusercontent.com/663460/26973090-f8fdc986-4d14-11e7-995a-e7c5e79ed925.png)](https://github.com/HeliBorg/HeliBoard/releases/latest)
[![Get it on IzzyOnDroid](https://gitlab.com/IzzyOnDroid/repo/-/raw/master/assets/IzzyOnDroid.png)](https://apt.izzysoft.de/fdroid/index/apk/helium314.keyboard)

---

## 🧭 Contents

- [Features](#-features)
- [Contributing](#️-contributing)
  - [Reporting issues](#reporting-issues)
  - [Translations](#translations)
  - [Sharing with the community](#sharing-with-the-community)
  - [Code contribution](#code-contribution)
- [Links](#-links)
- [License](#️-license)
- [Credits](#-credits)
  - [Funding](#funding)

---

## ✨ Features

- **Dictionaries** for suggestions and spell check
  - **Build your own,**
    or get them
    [from the dictionaries repository](https://codeberg.org/Helium314/aosp-dictionaries#dictionaries)
    (quality may vary).
  - **Emojis and scientific symbols:**
    additional dictionaries can provide suggestions for them, similar to "emoji
    search".
  - **Korean layouts**
    only get suggestions with
    [this dictionary](https://github.com/openboard-team/openboard/commit/83fca9533c03b9fecc009fc632577226bbd6301f);
    the tools in the dictionary repository can't create working dictionaries.
- **Themes:** customize style, colors and background image.
  - **Day and night:**
    can follow the system's setting on Android 10+ (and on some versions of
    Android 9).
  - **Dynamic colors** on Android 12+.
- **Emoji search,**
  inline and separate; it needs the
  [emoji dictionary](https://codeberg.org/Helium314/aosp-dictionaries).
- **Custom [layouts](layouts.md),**
  only available when _use system languages_ is off.
- **Custom special layouts,** like symbols, numbers or the functional keys.
- **Multilingual typing**
- **Glide typing,** only with a closed-source library ☹️
  - **Not included** in the app, as there is no compatible open-source library.
  - **Where to get it:**
    extract it from GApps packages (_swypelibs_), or download it
    [from this repository](https://github.com/erkserkserks/openboard/tree/46fdf2b550035ca69299ce312fa158e7ade36967/app/src/main/jniLibs)
    (click the file, then "raw" or the small download button).
- **Clipboard history**
- **One-handed mode**
- **Split keyboard**
- **Number pad**
- **Backup and restore** of your settings and learned word / history data.

For the [FAQ](https://github.com/HeliBorg/HeliBoard/wiki/FAQ),
[hidden features](https://github.com/HeliBorg/HeliBoard/wiki/9.-Hidden-features)
and more about the app and its features, visit the
[wiki](https://github.com/HeliBorg/HeliBoard/wiki).

---

## ❤️ Contributing

---

### Reporting issues

Whether you encountered a bug or want to see a new feature in HeliBoard, you
can contribute by
[opening a new issue](https://github.com/HeliBorg/HeliBoard/issues). Your help
is always welcome!

Before opening a new issue, check the following:

- **Does the issue already exist?**
  Make sure a similar issue has not been reported by browsing
  [existing issues](https://github.com/HeliBorg/HeliBoard/issues?q=). Search
  open and closed issues. For feature requests, also check the
  [FAQ](https://github.com/HeliBorg/HeliBoard/wiki/FAQ) and
  [hidden features](https://github.com/HeliBorg/HeliBoard/wiki/9.-Hidden-features).
- **Is the issue still relevant?**
  Make sure it is not already fixed in the latest version of HeliBoard.
- **Is it a single topic?**
  If you want to suggest multiple things, open multiple issues.
- **Did you use the issue template?**
  It makes life easier for our kind contributors by avoiding issues that miss
  key information.
- **Is it written by a human?**
  Do not use LLMs or similar to generate issues. Having LLMs help with
  translation or similar is acceptable, but must be disclosed. See also
  [AI_USAGE.md](AI_USAGE.md).

> ⚠️ An issue that ignores part of the issue template will likely get very low
> priority, as it is often needlessly hard to read or understand (huge
> screenshots, no proper description, or several topics at once). Blatant
> violation of the guidelines may get the issue closed.

If you're interested, read
[How to Report Bugs Effectively](https://www.chiark.greenend.org.uk/~sgtatham/bugs.html),
a useful (if longer) text about effective bug reporting.

---

### Translations

Translations can be added using
[Weblate](https://translate.codeberg.org/projects/heliboard/). You need an
account to update translations and add languages. Add the language you want
to translate to in Languages → Manage translated languages in the top menu
bar.

> ⚠️ A pull request that updates translations will not be accepted, as it may
> conflict with the Weblate translations.

Some notes on translations:

- **Changelogs:**
  when translating metadata, translating the changelogs is rather useless. They
  are available because translators asked for them.
- **`hidden_features_message`**
  is horrible to translate with Weblate, and serves little benefit as it's a
  copy of the
  [hidden features](https://github.com/HeliBorg/HeliBoard/wiki/9.-Hidden-features)
  in the wiki. It's in the app on user request.

---

### Sharing with the community

There are the [discussions on GitHub](https://github.com/HeliBorg/HeliBoard/discussions),
or if you prefer a more open network, [Lemmy](https://lemmy.world/c/Heliboard).
You can share your themes, layouts and dictionaries with other people:

- **Themes**
  can be saved and loaded using the menu at the top right of the _adjust colors_
  screen.
  - **Custom colors**
    can be shared in a separate
    [discussion section](https://github.com/HeliBorg/HeliBoard/discussions/categories/custom-colors).
  - **Theme collections**
    are available at
    [Star-Trowa/heliboard-themes](https://github.com/Star-Trowa/heliboard-themes)
    and [PickleHik3/droid-tings](https://github.com/PickleHik3/droid-tings).
- **Custom keyboard layouts**
  are text files whose content you can edit, copy and share.
  - **Main and special layouts:**
    this applies to main keyboard layouts and to the special layouts in advanced
    settings.
  - **Details** are in [layouts.md](layouts.md).
  - **Custom layouts**
    can be shared in a separate
    [discussion section](https://github.com/HeliBorg/HeliBoard/discussions/categories/custom-layout).
  - **Layout Maker:**
    [Roccobot's Layout Maker](https://roccobot.github.io/HeliBoard-RLM/) is a
    browser-based editor for JSON layout files.
- **Dictionaries** take a little more work.
  - **A wordlist first,**
    in the format of
    [the sample wordlist](https://codeberg.org/Helium314/aosp-dictionaries/src/branch/main/wordlists/sample.combined)
    and the repository readme.
    - **Load it directly:**
      HeliBoard loads a wordlist like any dictionary, but other AOSP keyboard
      forks will likely need the .dict file.
  - **Then compile it**
    with [external tools](https://github.com/remi0s/aosp-dictionary-tools).
    - **For the dictionaries repository**
      there's no need to compile it to a .dict file; add it to the
      [repository](https://codeberg.org/Helium314/aosp-dictionaries/) as it is.
  - **Share the result** (ideally with the wordlist) with other users.
  - **No new dictionaries in the app:**
    no further dictionaries will be added to this app, but you can add them to
    the
    [dictionaries repository](https://codeberg.org/Helium314/aosp-dictionaries).

---

### Code contribution

See the [contribution guidelines](CONTRIBUTING.md).

---

## 🔗 Links

- **Info**
  - **[Wiki](https://github.com/HeliBorg/HeliBoard/wiki),**
    including FAQ, help on customizing layouts, and gesture data gathering.
  - **[Layout documentation](layouts.md)**
    with more technical info on layout customization.
  - **[Creating custom dictionaries](https://codeberg.org/Helium314/aosp-dictionaries#wordlist-information)** (see also the top of the linked readme).
- **Community**
  - [Lemmy](https://lemmy.world/c/Heliboard)
  - [Reddit](https://www.reddit.com/r/HeliBoard)
  - [GitHub discussions](https://github.com/HeliBorg/HeliBoard/discussions)
- **Other**
  - [Translations](https://translate.codeberg.org/projects/heliboard/)
  - [Dictionaries](https://codeberg.org/Helium314/aosp-dictionaries)
  - **[k3lp](https://codeberg.org/k3lp/k3lp)**
    is a WIP library for keyboard layout parsing that will be implemented in
    HeliBoard when ready (created by
    [FlorisBoard](https://github.com/florisboard/florisboard/) maintainers).
  - **[swipe-o-scope](https://codeberg.org/eclexic/swipe-o-scope)**
    visualizes the gesture data created by gesture data gathering.

---

## ⚖️ License

HeliBoard (as a fork of OpenBoard) is licensed under the GNU General Public
License v3.0.

> 📜 Permissions of this strong copyleft license are conditioned on making
> available complete source code of licensed works and modifications, which
> include larger works using a licensed work, under the same license.
> Copyright and license notices must be preserved. Contributors provide an
> express grant of patent rights.

See the repository's [LICENSE](LICENSE) file.

Since the app is based on the Apache 2.0 licensed AOSP Keyboard, an
[Apache 2.0](LICENSE-Apache-2.0) license file is provided. The icon is
licensed under
[Creative Commons BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0/).
A [license file](LICENSE-CC-BY-SA-4.0) is also included.

---

## 🙏 Credits

- **Icon**
  by [Fabian OvrWrt](https://github.com/FabianOvrWrt) with contributions from
  [The Eclectic Dyslexic](https://github.com/the-eclectic-dyslexic)
- [OpenBoard](https://github.com/openboard-team/openboard)
- [AOSP Keyboard](https://android.googlesource.com/platform/packages/inputmethods/LatinIME/)
- [LineageOS](https://review.lineageos.org/admin/repos/LineageOS/android_packages_inputmethods_LatinIME)
- [Simple Keyboard](https://github.com/rkkr/simple-keyboard)
- [Indic Keyboard](https://gitlab.com/indicproject/indic-keyboard)
- [FlorisBoard](https://github.com/florisboard/florisboard/)
- [Our contributors](https://github.com/HeliBorg/HeliBoard/graphs/contributors)

---

### Funding

This project is funded through [NGI Mobifree Fund](https://nlnet.nl/mobifree),
a fund established by [NLnet](https://nlnet.nl) with financial support from the
European Commission's [Next Generation Internet](https://ngi.eu) program.
Learn more at the [NLnet project page](https://nlnet.nl/project/GestureTyping).

[![NLnet foundation logo](https://nlnet.nl/logo/banner.png)](https://nlnet.nl)

The project also benefits from donations provided by many users (thank you
all!).
