# EvoKB

EvoKB is an Android keyboard designed for private, on-device typing. It pairs local dictation and proofreading with a grouped symbol picker whose keys stay in predictable positions.

## Input, Layout and Theme

| Input | Layout | Theme |
| --- | --- | --- |
| ![Input settings with spacebar actions, swipe typing and autocorrect](media/settings-input.jpg) | ![General layout settings for keyboard height, letter height and row spacing](media/settings-layout.jpg) | ![Global theme settings for the keyboard background and cursor lens](media/settings-theme.jpg) |

The keyboard preview is hidden in these Android captures. Tap **Show keyboard preview** to see how a change looks as you edit.

## Customization

| Customize | What you can change |
| --- | --- |
| **Key appearance** | Fill, pressed color, label color, border color and width. Hide key backgrounds for a floating-letter look. |
| **Typography** | Font family, size, style and letter spacing. Individual keys can override the global style. |
| **Keyboard backdrop** | Use a solid color or an image. Adjust the image’s scale, position, blur and color overlay. |
| **Rows and effects** | Style the number and arrow rows, distinguish the suggestion bar, or add an animated effect such as RGB Keys or Signal Loss. |

### Key effects

Open **Theme → Main Keyboard → Effects** and choose **Breathing**. The letters and key borders glow in sync while the key faces keep their original color. Pick **Breathing color** under **Effect Colors**, then move **Breathing speed** from 1 (slowest) to 10 (fastest).

Recorded on a Pixel running EvoKB 1.0.123-beta.6. Each clip shows the same taps spelling `t.m. wrath`. Breathing is shown at 5/10. Select a name for the full-resolution MP4.

| **[Breathing](media/key-effects/breathing.mp4)** | **[RGB Lyfe](media/key-effects/rgb.mp4)** |
| :---: | :---: |
| ![Breathing while typing t.m. wrath](media/key-effects/breathing.gif) | ![RGB Lyfe while typing t.m. wrath](media/key-effects/rgb.gif) |
| **[Ares](media/key-effects/ares.mp4)** | **[Blood](media/key-effects/horror.mp4)** |
| ![Ares while typing t.m. wrath](media/key-effects/ares.gif) | ![Blood while typing t.m. wrath](media/key-effects/horror.gif) |
| **[Signal Loss](media/key-effects/signal_loss.mp4)** | **[Encrypted](media/key-effects/encrypted.mp4)** |
| ![Signal Loss while typing t.m. wrath](media/key-effects/signal_loss.gif) | ![Encrypted while typing t.m. wrath](media/key-effects/encrypted.gif) |
| **[Living Keys](media/key-effects/living.mp4)** | **[Penumbra Keys](media/key-effects/penumbra.mp4)** |
| ![Living Keys while typing t.m. wrath](media/key-effects/living.gif) | ![Penumbra Keys while typing t.m. wrath](media/key-effects/penumbra.gif) |

### Panel animations

**Development preview** · Watch the keyboard switch to Calculator. The loops are slowed down so you can compare the motion. Each MP4 plays at normal speed first, then at quarter speed.

In **Theme → Globals → Panel animation**, choose a default for every panel. Want Calculator to slide in but Notes to open with Dots? Pick an animation in each panel’s theme settings. Choose **Use global** to follow the default again, or **Off** for an instant switch.

#### Dots

Each circle reveals a piece of the calculator underneath. The circles grow until the last gaps between them disappear. [Watch Dots (MP4)](media/panel-animations/dots.mp4)

![Dots expanding across the keys to reveal Calculator](media/panel-animations/dots.gif)

#### Glitch and Penumbra

| [Glitch (MP4)](media/panel-animations/glitch.mp4) | [Penumbra (MP4)](media/panel-animations/penumbra.mp4) |
| :---: | :---: |
| ![Strips of key labels break apart and shift sideways](media/panel-animations/glitch.gif) | ![A glowing ring expands from the center of the keyboard](media/panel-animations/penumbra.gif) |

#### Slides

| [Slide from left (MP4)](media/panel-animations/left.mp4) | [Slide from right (MP4)](media/panel-animations/right.mp4) |
| :---: | :---: |
| ![Calculator slides in from the left](media/panel-animations/left.gif) | ![Calculator slides in from the right](media/panel-animations/right.gif) |

| [Slide from top (MP4)](media/panel-animations/top.mp4) | [Slide from bottom (MP4)](media/panel-animations/bottom.mp4) |
| :---: | :---: |
| ![Calculator slides down from the top](media/panel-animations/top.gif) | ![Calculator slides up from the bottom](media/panel-animations/bottom.gif) |

#### Fades

| [Fade in (MP4)](media/panel-animations/fade-in.mp4) | [Fade out (MP4)](media/panel-animations/fade-out.mp4) |
| :---: | :---: |
| ![Calculator fades in as the keys dim](media/panel-animations/fade-in.gif) | ![The keys fade away over Calculator](media/panel-animations/fade-out.gif) |

### Swipe trail effects

**Recorded on a Pixel with EvoKB 1.0.123-beta.4.** Each clip traces the same sideways figure eight twice at normal speed. The regular line keeps the full path visible until you lift your finger. Fire, Glitch and Penumbra fade behind you as you move.

Open **Theme → Swipe Trail** and turn on **Gesture trail**. For a regular line, leave all three effects off and adjust **Trail color**, **Trail size** and **Trail opacity**. To hide the trail without changing how you type, turn off **Gesture trail**.

[Compare all four trails side by side (MP4)](media/swipe-trails/compare.mp4) · Trail size: 5 dp · Opacity: 67%

| [Regular line (MP4)](media/swipe-trails/line.mp4) | [Fire (MP4)](media/swipe-trails/fire.mp4) |
| :---: | :---: |
| ![A blue line traces a sideways figure eight](media/swipe-trails/line.gif) | ![Orange flames rise from the swipe path](media/swipe-trails/fire.gif) |
| **[Glitch (MP4)](media/swipe-trails/glitch.mp4)** | **[Penumbra (MP4)](media/swipe-trails/penumbra.mp4)** |
| ![Colored fragments flicker behind the swipe](media/swipe-trails/glitch.gif) | ![A dark stroke with a pale halo follows the swipe](media/swipe-trails/penumbra.gif) |

## Keyboard setup gallery

Captured on Android by opening **Test → Test Keyboard**.

| Black · Action bar | White |
| --- | --- |
| ![Black keyboard with Clip action](media/action-black.png) | ![White QWERTY keyboard](media/suggestions-white.png) |
| **Red** | **Dark forest green · Navigation arrows** |
| ![Red QWERTY keyboard](media/terminal-red.png) | ![Forest green keyboard with four navigation arrows](media/arrows-forest.png) |

| Pure Black | Pure White |
| --- | --- |
| ![Black keys with white lettering](media/theme-showcase/pure-black.png) | ![White keys with black lettering](media/theme-showcase/pure-white.png) |

Same layout, opposite palettes: both keep the four-button toolbar, suggestions, number row, and navigation arrows. Key effects are off.

## Symbol organization

The Symbols panel groups punctuation, brackets, currency, and other marks by category. Scroll through them without losing the pinned number row or the bottom controls. Choose vertical or horizontal swipes in the symbol-key settings.

![Scrolling through symbol categories with the number row and bottom controls pinned](media/scrollable-symbols.gif)

## Emoji search

Browse 1,914 emoji across 98 categories or search offline by typing a word like `heart`.

| Browse | Search |
|:---:|:---:|
| ![Emoji grouped under Smiling Faces and Affectionate Faces](media/emoji-categories.png) | ![Typing heart with matching emoji above the keyboard](media/emoji-search.png) |

## Presets and saved setups

Open **Presets** from the side menu. **Built-in Presets** lets you preview a ready-made layout before applying it. Under **Saved Setups**, tap **Save current setup** to keep your current layout, features, and theme together so you can switch back later. You can also import and export setups.

| Built-in Presets | Saved Setups |
| --- | --- |
| ![Blank Slate keyboard preview and Apply button in Built-in Presets](media/presets-built-in.png) | ![Saved Setups showing My Setup and controls to save, import, or export setups](media/presets-saved.png) |

## Tools

Open **Tools** in the side menu to manage your dictionary, notes, clipboard, and calculator history.

| Personal Dictionary | Notes |
| --- | --- |
| ![Dictionary tab with word and phrase suggestions enabled](media/tools-dictionary.png) | ![Notes tab with the New Note button](media/tools-notes.png) |
| **Clipboard** | **Calculator History** |
| ![Clipboard tab with separate Unstarred and Starred lists](media/tools-clipboard.png) | ![Calculator History showing a saved calculation](media/tools-history.png) |

Use **⋮ → Select multiple** to check items in the current list. **Delete** appears in the same menu once items are checked. Starred clipboard clips are protected.

### On the keyboard

Open **Notes** or **Calc** from the keyboard’s Action bar without leaving the field you’re typing in.

| Notes | Calculator |
| --- | --- |
| ![Notes panel with New and Manage controls](media/tool-notes.png) | ![Calculator showing 4 × 8 = 32 with an Insert button](media/tool-calculator.png) |

## Theming showcase

These recordings show three native key effects as words are tapped in EvoKB’s Test screen.

### Blood

Blood-red lettering on white keys as “tonight’s the night” is typed. [Watch the MP4](media/theme-showcase/tonights-the-night.mp4).

![Blood typing demonstration](media/theme-showcase/tonights-the-night.gif)

### Cyberpunk Neon · Signal Loss

Cyan lettering and hot-pink outlines glitch as “signal lost” is typed. [Watch the MP4](media/theme-showcase/signal-loss.mp4).

![Cyberpunk Neon · Signal Loss typing demonstration](media/theme-showcase/signal-loss.gif)

### Gamer RGB · RGB Lyfe

Rainbow lettering cycles across black keys while typing “ready player one.” [Watch the MP4](media/theme-showcase/gamer-rgb.mp4).

![Gamer RGB · RGB Lyfe typing demonstration](media/theme-showcase/gamer-rgb.gif)

## Build from source

EvoKB 1.0.99 includes the Android keyboard in `app/` and the local proofreading library in `proofread-core/`. The offline voice model and its license are bundled under `app/src/main/assets/voice/`.

With JDK 17 or 21 and Android SDK 35 installed, set `ANDROID_HOME` to your SDK directory and run:

```sh
./gradlew :app:assembleDebug
```

The APK is written to `app/build/outputs/apk/debug/app-debug.apk`. Debug builds use Android’s local debug key and cannot replace a release-signed installation in place.
