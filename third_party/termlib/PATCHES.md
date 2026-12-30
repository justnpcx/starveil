# Vendored termlib 0.1.0 — patches

Upstream: https://github.com/connectbot/termlib
Tag `0.1.0` = commit `e3f4bdc3b3b5563fee54b0eca4b50d0e611bfd07`.
License: Apache-2.0 (`LICENSE`); bundled libvterm 0.3.3: MIT
(`src/main/cpp/libvterm/LICENSE`).

This directory is a vendored copy of the upstream `lib` module with the
following local patches. Everything else is unmodified upstream source.

## Native (libvterm / JNI)

1. **DECSET 2004 state exposed to Java**
   - `libvterm/include/vterm.h`: added `VTERM_PROP_BRACKETPASTE` (10).
   - `libvterm/src/vterm.c`: `vterm_get_prop_type()` returns bool for it.
   - `libvterm/src/state.c`: `set_dec_mode(2004)` calls
     `settermprop_bool(state, VTERM_PROP_BRACKETPASTE, val)`;
     `vterm_state_reset()` initializes it to 0.
2. **Suppress terminal-generated query responses**
   - `libvterm/include/vterm.h` / `vterm.c` / `vterm_internal.h`: new
     `vterm_set_suppress_responses(vt, suppress)` flag.
   - `libvterm/src/state.c`: DA / secondary DA, DSR 5/6 (CPR), DECRQM,
     DECRQSS (`DCS $q`), XTVERSION and focus reports are not emitted while
     the flag is set. Keyboard output (`keyboard.c`) is unaffected.
   - `Terminal.h` / `Terminal.cpp`: `setSuppressResponses()` +
     `nativeSetSuppressResponses` JNI entry.
3. **Bracketed-paste property forwarding**
   - `Terminal.cpp` already forwards `VTERM_PROP_BRACKETPASTE` through
     `invokeSetTermProp`; the Kotlin side now maps it (below).

## Kotlin

4. **Configurable scrollback limit**
   - `TerminalEmulatorFactory.create(..., maxScrollbackLines: Int = 10_000)`
     (upstream hard-coded 1000).
5. **Query-response suppression switch**
   - `create(..., suppressQueryResponses: Boolean = true)`; applied through
     `TerminalNative.setSuppressResponses()`.
6. **Correct VTermProp numbering + bracketed paste/title getters**
   - `TerminalEmulatorImpl.setTermProp`: `VTERM_PROP_TITLE` is 4 (upstream
     checked 7), `VTERM_PROP_CURSORSHAPE` is 7 (upstream checked 6), new
     `VTERM_PROP_BRACKETPASTE` (10) sets `isBracketedPasteEnabled`.
   - `TerminalEmulator` exposes `isBracketedPasteEnabled`, `terminalTitle`.
7. **Copy helpers**
   - `TerminalEmulator.getVisibleText()` / `getFullText()` (scrollback +
     visible), joining soft-wrapped rows back into logical lines.
8. **Selection / copy correctness with wide characters**
   - `SelectionManager.getSelectedText()` maps visual columns to the
     compressed cell list (wide cells span 2 columns but are stored once);
     `findWordBoundaries()` / `lastContentCol()` use visual columns.
9. **Compose mode / IME**
   - `ComposeMode.deleteLastChar()` removes a full code point plus trailing
     combining marks.
   - `ImeInputView`: `IME_FLAG_NO_PERSONALIZED_LEARNING`; a `(0,0)`
     `deleteSurroundingText` with an empty IME buffer no longer forwards DEL;
     `setComposingText()` forwards deltas in both compose (overlay) and raw
     (TYPE_NULL) modes; `finishComposingText()` finalizes the pending
     composition per InputConnection semantics (compose mode drops the overlay
     copy and commits the text to the terminal; raw mode already forwarded the
     deltas) instead of treating it as a cancel, so Sogou's English mode
     (`setComposingText("abc")` → `finishComposingText()` → `commitText(" ")`)
     no longer drops the word; `commitText()` still owns its own backspace
     reconciliation.
   - `Terminal` compose overlay wraps long buffers across rows instead of
     truncating with `…`, underlines the preview, and accepts host colors.
10. **Rendering / gestures**
    - `Terminal`: `cursorBlinkEnabled` (no blink), `cursorColor` (theme
      accent), selection menu container/content colors, `onFontSizeChange`
      (pinch release emits the candidate font size for host snapping),
      `onCopyToClipboard` hook so the host can mark clipboard content
      sensitive / show a toast.
    - Selection/handle drag auto-scrolls when the pointer is held near the
      top/bottom edge.
11. **Resources**
    - Added `values-zh` and `values-b+zh+Hant` translations for the selection
      menu strings (required by this repo's `checkTranslations` task).
12. **C-stage terminal hooks**
    - `ComposeController.cancelComposition()` (default no-op; the Android
      implementation cancels the IME composition and resets the IME buffer).
    - `Terminal`: new `onHyperlinkClickWithText: ((String, String?) -> Unit)?`
      so the host receives the OSC 8 anchor text alongside the URL; falls back
      to `onHyperlinkClick` when omitted. New `onComposeBufferChanged` reports
      the compose-mode buffer so the host can clear one-shot modifiers when a
      composition starts/commits.
    - `TerminalScreenState.getHyperlinkTextAt(row, col)` resolves the OSC 8
      anchor text at a cell.
13. **C-2 terminal tap re-shows a system-dismissed IME**
    - `Terminal`: the tap handler now calls `imeInputView?.showIme()` in
      addition to `focusRequester.requestFocus()`. When the system back key
      dismissed the IME while `showSoftKeyboard` was still `true`, the
      `shouldShowIme` effect did not re-run, so tapping the terminal could not
      bring the keyboard back.
14. **C-4 terminal row pitch follows the 1.3 x font size design law**
    - `Terminal`: `baseCharHeight` was `ceil(descent - ascent)`, i.e. the font's
      natural 1.32em (JetBrains Mono: 51.6px at 13.03dp on a 3px/dp 360dp
      screen), rounded up to 52px. That yielded 34 rows for a 1779px terminal
      area where the design formula `floor(availableHeight / (1.3 * textSize))`
      requires 35, and the pty was resized to the same 34 rows.
    - `baseCharHeight` is now derived from `textSize * 1.3`: it picks the
      integer pixel pitch (`floor` or `ceil` of `1.3 * textSize`) that yields
      exactly `floor(availableHeight / (1.3 * textSize))` rows, falling back
      to `floor(availableHeight / targetRows)`. At 360dp this is 50px -> 35
      rows (1750px of 1779px), matching the formula and the pty `stty size`.
      `availableWidth`/`availableHeight` declarations moved above it so the
      pitch can react to the measured terminal area.
15. **C-5 soft-wrap flag propagates when the wrapped row arrives later**
    - `TerminalEmulatorImpl.updateLine`: a row's `softWrapped` flag is read from
      the *next* row's libvterm `continuation` bit, which is only set when the
      next row starts. If damage for a long line is processed between rows
      (the line arrives in several chunks), each row was last updated before
      its successor's continuation bit existed, so every wrapped row was
      copied as a separate line.
    - `updateLine` now also reads `getLineContinuation(row)` and refreshes the
      previous row's `softWrapped` flag when this row is updated. Copying a
      120-char line wrapped over 44-column rows (44+44+32) now yields a single
      120-char logical line in `getVisibleText()`/`getFullText()`.
    - `libvterm/src/screen.c` `resize_buffer`: with reflow disabled (the
      default), each new row is a 1:1 copy of one old row, but the code reset
      `continuation` to 0 on every row. Showing or hiding the IME resizes the
      screen (rows only) and wiped all soft-wrap markers, so copying after a
      resize split wrapped lines again. Without reflow the old row's
      `VTermLineInfo` is now copied verbatim.
    - `TerminalEmulatorImpl.pushScrollbackLine`: libvterm's `sb_pushline`
      callback always inspects row 1's continuation, which is wrong when a
      resize pushes multiple rows. The pushed line now prefers
      `currentLines[0].softWrapped`, which `updateLine` already maintains.
    - `TerminalEmulatorImpl.popScrollbackLine`: scrollback lines store cells
      compacted (one cell per character, wide chars have `width = 2`), while
      libvterm's `sb_popline` path lays the row back into the screen by
      advancing `pos.col += cell.width`. The old code copied cells into
      consecutive indices, so wide chars overlapped and the next step read
      the wrong columns; showing/hiding the IME (growing the screen back)
      popped rows from scrollback and garbled CJK lines ("中文选区测试-甲乙丙丁"
      became "中甲"). Cells are now expanded to column positions again, with
      blanks filling the second column of wide chars and the row tail.
16. **D-4 OSC 52 payload must not be base64-decoded twice**
    - Native `Terminal::termSelectionSet` receives the clipboard bytes already
      decoded by libvterm and forwards them verbatim as `"c;" + decoded` to
      `TerminalEmulator`'s OSC callback.
    - `OscParser.handleOsc52` still tried `Base64.Default.decode(data)` first
      and only fell back to the raw string on failure, so any decoded text
      that happens to be valid base64 (e.g. `TEST`) was corrupted
      (`TEST` -> `LD?`). It now uses the payload after `;` as-is (libvterm is
      the single base64 decoder); `?` read requests remain ignored.
17. **Wide-character cell runs use UTF-16 char count consistently**
    - `Terminal.cpp getCellRun` returns the number of UTF-16 chars written
      into `chars[]`, not the number of columns. `TerminalEmulator.updateLine`
      looped while `cellsInRun < runLength` where `cellsInRun` counted columns;
      a wide cell advances `cellsInRun` by 2 but only consumes 1 char, so the
      loop stopped early and re-fetched the remainder of the run on the next
      iteration. The loop is now bounded by `charIndex < runLength`.
    - `getCellRun` also wrote surrogate pairs and empty cells without checking
      the 256-entry stack buffer (a supplementary code point at slot 255 wrote
      `chars[256]`). Writes are bounds-checked, and a wide char's continuation
      column (`chars[0] == (uint32_t)-1`) is emitted as a blank column instead
      of a garbage surrogate pair.
    - `CellRun.runLength` comment now documents the UTF-16 char-count meaning.
18. **Compose/IME backspace counts use code points and grapheme clusters**
    - `ComposeMode.deleteLastChar()` skipped combining marks *before* the last
      code point instead of trailing marks after it, so deleting a decomposed
      cluster ("e\u0301") removed only the accent and left the base behind.
      It now removes the trailing combining marks together with their base
      code point (surrogate pairs still stay whole).
    - `ImeInputView` counted `composingText.length` (UTF-16 units) when sending
      DEL events to reconcile composition/commit. A surrogate pair (emoji) or
      combining sequence therefore sent one extra DEL; once the compose buffer
      was empty that DEL fell through to `KeyboardHandler` and deleted a
      character on the remote shell. Counts now use compose clusters
      (NFC + base code points) in compose mode and code points in raw mode;
      `deleteSurroundingText` truncation matches the same unit.
