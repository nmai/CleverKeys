---
title: Adding Layouts
description: Install and manage keyboard layouts
category: Layouts
difficulty: beginner
---

# Adding Layouts

Install new keyboard layouts to support different languages and keyboard styles.

## Quick Summary

| What | Description |
|------|-------------|
| **Purpose** | Add new keyboard layouts |
| **Access** | Layouts are bundled or added via language packs |
| **Options** | QWERTY variants, language-specific layouts |

## Built-in Layouts

CleverKeys includes several pre-installed layouts:

| Layout | Description |
|--------|-------------|
| **QWERTY** | Standard US English layout |
| **AZERTY** | French keyboard layout |
| **QWERTZ** | German keyboard layout |
| **Dvorak** | Alternative English layout |
| **Colemak** | Ergonomic alternative layout |

### Familiar-style layouts

If you are coming from another phone keyboard, four US-English QWERTY layouts copy the
arrangement of its default letter pane, so your thumbs find keys where they expect them, and
each comes with that keyboard's **look** — colours, key shapes and gaps, in light and dark
following your system (see [Themes](../customization/themes.md#familiar-looks)). With several
of them enabled, swiping the space bar switches both the layout and the look.
Add one from **Settings > Layout Manager > Add Layout**.

| Layout | Number row | Letter hints | Bottom row (key widths) |
|--------|------------|--------------|-------------------------|
| **QWERTY (iOS-style)** | none | none | 123 (1.25) · emoji (1.25) · space (5) · return (2.5) |
| **QWERTY (Gboard-style)** | none | digits 1–0 on the top row | ?123 (1.5) · comma (1) · emoji (1) · space (4) · period (1) · enter (1.5) |
| **QWERTY (SwiftKey-style)** | none | digits 1–0 up on the top row (symbols `% ^ ~ \| [ ] < > { }` up-right), `@ # & * - + = ( )` and `_ $ " ' : ; /` up below — not drawn | 123 (1) · emoji (1) · comma, mic above (1) · space (4.5) · period, `? !` (1) · enter (1.5) |
| **QWERTY (Samsung-style)** | none | none | !#1 (1.5) · comma, emoji above (1) · space (5) · period (1) · enter (1.5) |

**On a folding phone**, add **QWERTY (Gboard-style, split)** instead of QWERTY (Gboard-style).
While the phone is open it is Gboard's split keyboard: two halves with a gap between them, G and V
on both, and the symbol pages and number pad split the same way (the 0-9 key opens the number
pad). While the phone is closed the same layout is the ordinary QWERTY (Gboard-style), so there is
nothing to switch. It goes by the screen's smallest width: 600 dp or more is split, which includes
tablets. To type on an unsplit keyboard with the phone open, use QWERTY (Gboard-style) there;
CleverKeys remembers the layout you chose on a wide screen and on a narrow one separately.
Short-swipe customizations are stored per key, so both forms share them. A copy made by changing a
layout's own subkeys applies to the form it was made from only.

All four keep the half-key indent of the second row and have all 26 letters as keys, so
both swipe engines serve them as they serve standard QWERTY. Their own bottom row replaces
CleverKeys' standard one, so the standard row's keys moved to corners: Ctrl and Fn on the
123 key; settings, clipboard, GIF and the keyboard picker on the emoji key (Samsung-style: on
the comma); arrows, Home/End of document and dictation on enter (SwiftKey-style: dictation
on the comma); and the space bar still moves the cursor when you slide along it.

What they cannot copy:

- **Symbol pages on iOS-style and SwiftKey-style.** 123 opens CleverKeys' own number pane, not
  the other keyboard's symbol pages. Gboard-style (?123, then `=\<`) and Samsung-style (!#1, then
  1/2) do have their keyboard's two pages; ABC returns to the letters, and the number pane is a
  right swipe on ?123 or !#1 (on Gboard-style's pages also the 0-9 key, where Gboard has 1234).
- **Press-and-hold menus.** Hints are swipe corners here: swipe toward the hint or, with
  the subkey popover on, hold the key. iOS-style accents come from your language's extra
  keys.
- **Keys drawn outside the keyboard**, such as the iPhone's globe and microphone buttons
  below the keys: these are the keyboard-picker and dictation corners instead.
- **Extra Keys.** Keys enabled under **Settings > Extra Keys** (for example cut/copy/paste
  on Z/X/C/V) are still added as on every layout; turn them off there for a cleaner board.
- **Fonts, icons and see-through effects.** The looks use the phone's standard font and
  CleverKeys' own icons; iOS 26's translucent "glass" background is drawn as a flat colour,
  and Gboard's Material You colours use one fixed palette rather than your wallpaper's.

To keep your own theme on one of these layouts, set its **Theme** chip in Layout Manager to
**Follow global theme**. Their looks draw only the hints the real keyboards show (Gboard's
top-row digits; none on the others), but every corner still works when you swipe toward it;
**Settings > Appearance > Show gesture hints on familiar looks** draws them all.

These layouts and looks copy a key arrangement and a visual style only; they use no artwork,
icons or fonts from those keyboards. CleverKeys is not affiliated with or endorsed by Apple,
Google, Microsoft or Samsung; iOS, Gboard, SwiftKey and Samsung Keyboard are their owners'
trademarks.

## Adding Language Layouts

### Via Language Pack Import

To add layouts for other languages:

1. Build or obtain a language pack (see [Language Packs](language-packs.md))
2. Go to **Settings > 🌐 Multi-Language**
3. Tap **Import Pack** and select the language pack `.zip`
4. The dictionary is installed and the language becomes selectable (its layout ships with the app)

See [Language Packs](language-packs.md) for details.

### Bundled Languages

Some languages come pre-bundled:

| Language | Layout | Dictionary |
|----------|--------|------------|
| English | QWERTY | Included |
| Spanish | QWERTY (ES) | Included |
| French | AZERTY, QWERTY (FR) | Included |
| German | QWERTZ | Included |
| Portuguese | QWERTY (PT) | Included |
| Italian | QWERTY (IT) | Included |

## Managing Layouts

### View Available Layouts

The keyboard uses the layout associated with your configured language:

1. Go to **Settings** and scroll to **Multi-Language** section
2. Your primary language determines the default layout
3. Secondary language can use the same or different layout

### Enabling Multiple Layouts

To switch between layouts:

1. Configure languages in **Multi-Language** section
2. Use `switch_forward` / `switch_backward` commands to cycle
3. See [Switching Layouts](switching-layouts.md) for details

## Layout Types

### Language Layouts

Optimized for specific languages:

| Type | Examples |
|------|----------|
| **Latin** | QWERTY, AZERTY, QWERTZ |
| **Extended** | Nordic, Spanish, Portuguese accents |
| **Alternative** | Dvorak, Colemak |

### Specialized Layouts

For specific use cases:

| Layout | Use Case |
|--------|----------|
| **Number Pad** | Numeric input |
| **Emoji** | Emoji keyboard |

## Tips and Tricks

- **Start simple**: Enable 1-2 layouts maximum for easy switching
- **Match language**: Use layouts designed for your language's characters
- **Learn subkeys**: Each layout has character subkeys for accents and symbols
- **Multi-Language**: For bilingual typing, consider Multi-Language mode instead of switching

> [!TIP]
> You don't need separate layouts for bilingual typing. Enable Multi-Language mode to get predictions from both languages on one layout.

## Limitations

| Feature | Status |
|---------|--------|
| **Custom layout creation** | Available: add your own layout XML in Layout Manager, see [Custom Layouts](custom-layouts.md) |
| **Layout import** | Language packs bring dictionaries, not layouts; a layout is either built in or pasted as custom XML |
| **Per-app layouts** | Not supported |

## Common Questions

### Q: How do I get layouts for my language?

A: Build a language pack using the provided Python scripts, then import via Settings > 🌐 Multi-Language > Import Pack. The pack provides the dictionary; the matching layout must exist in the app's layout list or be added as a [custom layout](custom-layouts.md).

### Q: Can I create custom layouts?

A: Custom layout creation is not currently available in the app. Layouts are provided via language packs.

### Q: Why can't I find my language's layout?

A: Check if a language pack is available. If not, request it via GitHub issues or create one using the build scripts (see [Language Packs](language-packs.md)).

### Q: Do I need different layouts for different languages?

A: Not always. Many Latin-alphabet languages work on QWERTY with subkeys for accented characters. Multi-Language mode provides predictions for multiple languages on one layout.

## Related Features

- [Switching Layouts](switching-layouts.md) - Change between layouts
- [Language Packs](language-packs.md) - Download language support
- [Multi-Language](multi-language.md) - Type in multiple languages
- [Backup & Restore](../troubleshooting/backup-restore.md) - Save your configuration
