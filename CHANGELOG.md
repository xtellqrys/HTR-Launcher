# Changelog

## 1.0.16

### Minecraft UI
- Restored vanilla-style layouts and action order for the title, pause, and Options screens while retaining HTR theme styling.
- Added the small HTR settings shortcut to the native Options screen.
- Kept title and pause menu controls within small scaled game windows.
- Normalized installed-mod icons, matched Mod Menu's library/child filtering metadata, and exposed optional Mod Menu configuration screens.
- Added Esc-to-unbind and mouse-button capture to the HTR keybind editor; key changes persist through Minecraft's options.
- Routed Save and Quit through Minecraft's normal local-world disconnect and save flow.
- Reworked the HUD editor toolbar, profile picker, selection handles, and adaptive toolbar placement.
- Simplified HTR Client module cards with icon-only settings/favorite controls, single-line descriptions, and full-width status toggles.
- Added distinct procedural module icons and kept narration text available through accessible button labels and hover tooltips.

### Media
- Use Windows system media sessions for launcher and in-game media controls; Spotify API, OAuth, and client-ID setup are not required.

### Build and verification
- Synchronized launcher version metadata to 1.0.16.
- Frontend build/lint, Rust formatting/tests, and Fabric tests/build pass locally.
