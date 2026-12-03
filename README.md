# ⌨️ 8bit keyboard

8bit keyboard is a fork of [HeliBoard](https://github.com/HeliBorg/HeliBoard), based on its latest stable release (4.2).
For the features and documentation of the original keyboard, see HeliBoard's [feature list](https://github.com/HeliBorg/HeliBoard#features) and [wiki](https://github.com/HeliBorg/HeliBoard/wiki).

[<img src="docs/get-apk.svg" alt="Get APK from GitHub" height="60">](https://github.com/8bit-industries/keyboard/releases/latest)

## 🧭 Contents

- [Fixes](#️-fixes)
  - [Physical keyboard capabilities](#️-physical-keyboard-capabilities)
    - [Crash on Space or Enter with a modifier](#-crash-on-space-or-enter-with-a-modifier)
    - [Suggestions lag behind on a physical keyboard](#-suggestions-lag-behind-on-a-physical-keyboard)
    - [Toolbar under the system's bottom bar](#-toolbar-under-the-systems-bottom-bar)
    - [Pop-ups above the keyboard and the text field](#-pop-ups-above-the-keyboard-and-the-text-field)
    - [Switch language with Ctrl+Space](#-switch-language-with-ctrlspace)
    - [Swipe the suggestion bar to move the cursor](#-swipe-the-suggestion-bar-to-move-the-cursor)
    - [Emoji view from a physical keyboard](#-emoji-view-from-a-physical-keyboard)
    - [Inline emoji search from a physical keyboard](#-inline-emoji-search-from-a-physical-keyboard)
  - [Shift-ed letters stay in the word](#-shift-ed-letters-stay-in-the-word)
- [Release signing](#-release-signing)
- [License](#️-license)
- [Credits](#-credits)

## 🛠️ Fixes

Fixes in this fork's [releases](https://github.com/8bit-industries/keyboard/releases):

---

### ⌨️ [Physical keyboard capabilities](https://github.com/8bit-industries/keyboard/issues/2)

Makes the keyboard fully usable from a physical keyboard when it shows only its toolbar. The fixes below each cover one part of that.

---

#### 💥 [Crash on Space or Enter with a modifier](https://github.com/8bit-industries/keyboard/issues/5)

With "Hardware keyboard support" on, Ctrl+Space and similar combinations crash the keyboard. After the fix such a key press is left to Android.

---

#### 🐢 [Suggestions lag behind on a physical keyboard](https://github.com/8bit-industries/keyboard/issues/6)

Text typed on a physical keyboard does not update the suggestion bar. After the fix every hardware key refreshes the suggestions, as on-screen keys do.

---

#### 📐 [Toolbar under the system's bottom bar](https://github.com/8bit-industries/keyboard/issues/8)

In toolbar-only mode the toolbar is drawn underneath the system's navigation bar. After the fix it sits above it, and the emoji and clipboard views can be opened from the toolbar.

---

#### 💬 [Pop-ups above the keyboard and the text field](https://github.com/8bit-industries/keyboard/issues/9)

Short messages such as "Copied" appear just above the keyboard, and above the text field when the app reports where it is. Messages stack, with at most three shown at once.

---

#### 🌐 [Switch language with Ctrl+Space](https://github.com/8bit-industries/keyboard/issues/10)

Ctrl+Space walks forward through the enabled languages and Shift+Ctrl+Space backward, with a small pill showing the new language. At the end of the list it hands over to the next keyboard app.

---

#### 👆 [Swipe the suggestion bar to move the cursor](https://github.com/8bit-industries/keyboard/issues/11)

In toolbar-only mode there is no space bar to swipe. A sideways swipe on the suggestion bar does what the space bar swipe is set to do.

---

#### 😀 [Emoji view from a physical keyboard](https://github.com/8bit-industries/keyboard/issues/12)

Arrow keys move a selection through the emoji, Enter enters it, Tab switches category and holding Enter opens the skin tones. The emoji key of the Clicks Power Keyboard opens and closes the view.

---

#### 🔍 [Inline emoji search from a physical keyboard](https://github.com/8bit-industries/keyboard/issues/46)

With "Inline emoji search" on, typing `:` and a name, such as `:shrug`, fills the suggestion bar with emoji. Down selects one, Left and Right move along the bar and Enter enters it in place of `:name`. Holding Enter opens the skin tones.

---

### 🔠 [Shift-ed letters stay in the word](https://github.com/8bit-industries/keyboard/pull/48)

A letter typed with Shift or Caps Lock on a physical keyboard was not added to the word being typed, so an emoji entered next landed in front of it. The letter now joins the word, as a tapped capital does. This bug is also in HeliBoard itself.

---

## 🔏 Release signing

Every build but a pull request's is signed, so merges to `beta` release a signed APK. [signing.sh](signing.sh) walks a maintainer through its key: it creates the keystore, has you back it up in your password manager, then sets the four `ANDROID_*` signing secrets of the repository.

```bash
./signing.sh                                              # 8bit-industries/keyboard
./signing.sh your-org/your-repo                           # another repository
./signing.sh --keystore=path/to/key.p12 --alias=upload    # a keystore from elsewhere, its key 'upload'
./signing.sh --help                                       # every flag
```

> ❌ The key is the app's identity: Android only installs an update signed with the same key. Lose the keystore or its password and every user has to uninstall the app, with its data, to update.

> ℹ️ Needs bash 4.4 or newer, gh with admin rights on the repository, and a JDK for keytool.

## ⚖️ License

8bit keyboard, like HeliBoard (a fork of OpenBoard), is licensed under the GNU General Public License v3.0.

> 📜 Permissions of this strong copyleft license are conditioned on making available complete source code of licensed works and modifications, which include larger works using a licensed work, under the same license. Copyright and license notices must be preserved. Contributors provide an express grant of patent rights.

See the repository's [LICENSE](LICENSE) file.

Since the app is based on the Apache 2.0 licensed AOSP Keyboard, an [Apache 2.0](LICENSE-Apache-2.0) license file is provided.
The icon is licensed under [Creative Commons BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0/). A [license file](LICENSE-CC-BY-SA-4.0) is also included.

## 🙏 Credits

- [HeliBoard](https://github.com/HeliBorg/HeliBoard)
- [HeliBoard's contributors](https://github.com/HeliBorg/HeliBoard/graphs/contributors)
- **Icon**
  by [Fabian OvrWrt](https://github.com/FabianOvrWrt) with contributions from
  [The Eclectic Dyslexic](https://github.com/the-eclectic-dyslexic)
- [OpenBoard](https://github.com/openboard-team/openboard)
- [AOSP Keyboard](https://android.googlesource.com/platform/packages/inputmethods/LatinIME/)
- [LineageOS](https://review.lineageos.org/admin/repos/LineageOS/android_packages_inputmethods_LatinIME)
- [Simple Keyboard](https://github.com/rkkr/simple-keyboard)
- [Indic Keyboard](https://gitlab.com/indicproject/indic-keyboard)
- [FlorisBoard](https://github.com/florisboard/florisboard/)

HeliBoard is funded through the [NGI Mobifree Fund](https://nlnet.nl/mobifree), a fund established by [NLnet](https://nlnet.nl) with financial support from the European Commission's [Next Generation Internet](https://ngi.eu) program. Learn more at the [NLnet project page](https://nlnet.nl/project/GestureTyping).
