# HTR Client Phase 7 Test Checklist

## Automated verification

| Check | Result |
|---|---|
| Launcher ESLint (`npm run lint`) | PASS |
| Launcher TypeScript and production build (`npm run build`) | PASS |
| Rust formatting (`cargo fmt -- --check`) | PASS |
| Launcher native tests (`cargo test`) | PASS — 32 tests |
| Fabric tests and remapped build (`gradlew.bat test build --rerun-tasks`) | PASS |
| Embedded client-mod JAR | PASS — SHA-256 matches the Fabric build; media classes and mixin are packaged |

These are build, serialization, configuration, and packaging checks. They do **not** prove in-game rendering or runtime behavior.

## Runtime checklist

For each module, enable it, verify the expected behavior, change each listed option away from its default and back, disable the module, and confirm its effect is removed. Reopen the game/config to check persistence. All modules below compile in the Fabric build; the in-game tests are **NOT RUN**.

All HUD modules also inherit the shared HUD controls: position/anchor, scale, opacity, tint, background mode/color, corner radius, and font. Their module toggle controls visibility. Test dragging, resizing, screen-edge anchoring, and profile save/load in the HUD editor separately.

| Module | Toggle and options to exercise | Expected behavior | Build | In game |
|---|---|---|---|---|
| FPS | Toggle; Label, Text color, Background, Show min/average | Live frame rate; optional sample statistics and background follow settings | PASS | NOT RUN |
| Clock | Toggle; Clock source, 24-hour format | Shows selected local or world time format | PASS | NOT RUN |
| Memory | Toggle; Show maximum memory, Text color | JVM used/maximum memory values update; maximum can be hidden | PASS | NOT RUN |
| Armor Status | Toggle; Show durability | Equipped armor and durability appear; durability detail can be hidden | PASS | NOT RUN |
| CPS | Toggle; Show right click, Separator, Text color, Background | Counts left/right clicks per second and applies display options | PASS | NOT RUN |
| Key Strokes | Toggle; Key size, Pressed color, Unpressed color, Fade time, Show CPS inside mouse keys, Show Shift, Show Ctrl | Pressed movement/mouse/modifier keys animate and respect selected size/colors/options | PASS | NOT RUN |
| Coordinates | Toggle; Decimals, Text color, Orientation, Show facing, Show biome, Background | Displays current position and selected facing/biome details | PASS | NOT RUN |
| Day Counter | Toggle; Prefix, Text color, Background | Displays the current world day with configured prefix/style | PASS | NOT RUN |
| Direction HUD | Toggle | Cardinal indicators track player heading | PASS | NOT RUN |
| Potion Effects | Toggle; Blink when expiring, Show hidden effects, Orientation | Active effects and durations update; selected orientation/visibility/blink applies | PASS | NOT RUN |
| Potion Counter | Toggle; Tracked effect IDs, Show potion item type | Counts matching potion items; empty tracked list means all supported potion types | PASS | NOT RUN |
| Item Counter | Toggle; Item IDs, Text color | Counts configured inventory item IDs and updates as inventory changes | PASS | NOT RUN |
| Ping | Toggle; Good ping threshold, Warning ping threshold, Good color, Warning color, Bad color, Background | Shows connection latency and changes threshold color at configured boundaries | PASS | NOT RUN |
| Media Player | Toggle; Layout, Title color, Artist color, Progress color | Shows Windows SMTC metadata, cover art and progress; buttons/keys send play-pause, previous and next; compact/full and colors apply | PASS | NOT RUN |
| Server Address | Toggle; Hide server address, Singleplayer label | Shows the connected server address or configured singleplayer label | PASS | NOT RUN |
| Reach Display | Toggle; Decimal places, Text color, Background | Displays distance for the last server-confirmed hit, not a client-only reach estimate | PASS | NOT RUN |
| Combo Counter | Toggle; Combo reset time, Text color | Counts consecutive confirmed hits on the same target and resets after the timeout | PASS | NOT RUN |
| Cooldowns | Toggle; Ender pearl, Chorus fruit, Shield, Totem, Bar color | Shows enabled item cooldown progress and hides disabled cooldown rows | PASS | NOT RUN |
| Scoreboard | Toggle; Hide numbers, Background, Scoreboard scale, Text shadow, Text color | Restyles the vanilla sidebar while applying visibility and scale options | PASS | NOT RUN |
| Titles | Toggle; Scale, Horizontal offset, Vertical offset, Duration multiplier, Hide titles, Title color | Restyles/repositions vanilla title and subtitle; hide and timing options take effect | PASS | NOT RUN |
| Attack Indicator | Toggle; Style, Indicator color | Shows the selected vanilla attack-cooldown indicator without changing combat | PASS | NOT RUN |
| View Angles | Toggle; Decimal places, Text color | Displays current player yaw and pitch at configured precision | PASS | NOT RUN |
| Saturation | Toggle; Decimal places, Text color | Displays the saturation data available through Minecraft's client API | PASS | NOT RUN |
| Crosshair | Toggle; Shape, Size, Thickness, Gap, Outline, Color, Dynamic spread, Hide in third person | Renders the selected crosshair and applies geometry/color/spread/third-person options | PASS | NOT RUN |
| Hit Color | Toggle; Color, Opacity | Applies configured color and opacity to the client-side hurt flash | PASS | NOT RUN |
| Particle Changer | Toggle; Global density, Hidden particle types, Per-type density | Hides/reduces selected client-rendered particle types; disabling restores normal rendering | PASS | NOT RUN |
| Time Changer | Toggle; Time of day | Changes only the local rendered overworld sky time | PASS | NOT RUN |
| Toggle Sneak/Sprint | Toggle; Toggle sneak, Toggle sprint, Show status | Selected vanilla movement keys latch on press and release on a subsequent press; status follows configuration | PASS | NOT RUN |
| Zoom | Toggle; Zoom multiplier, Transition duration; Zoom keybind | Held key smoothly zooms to configured magnification and returns when released | PASS | NOT RUN |
| Waypoints | Toggle; Auto waypoint on death, Maximum render distance, Render beam, Render label and distance | Saved markers render within range with configured beam/label; optional death marker is created | PASS | NOT RUN |
| Tab Editor | Toggle; Hide ping bars, Sort mode, Color names, Name color, Maximum columns, Show header, Show footer | Player list reflects sorting, columns, colors, and visibility settings | PASS | NOT RUN |
| Chat | Toggle; Background opacity, Font scale, Width, Height, Retained messages, Timestamps, Compact duplicate messages, Text shadow, Unlimited chat history | Chat display and history follow configured dimensions, formatting, and retention behavior | PASS | NOT RUN |
| Nick Hider | Toggle; Replacement name | Replaces the local player's account name in supported client-rendered text; server identity is unchanged | PASS | NOT RUN |
| Screenshot Helper | Toggle; Show confirmation; F9 keybind | Captures through Minecraft's screenshot API and optionally shows confirmation | PASS | NOT RUN |
| Freelook | Toggle; V keybind; Server-compatible mode guard | Camera view rotates without changing player movement; remains blocked in Server-compatible mode | PASS | NOT RUN |
| FPS Preset | Toggle; Particle quality | Applies selected particle-quality preset and restores the previous setting when disabled | PASS | NOT RUN |
| Custom Cursor & Scroll | Toggle; Cursor style, Scroll speed | Uses selected cursor and applies scroll multiplier in supported HTR lists | PASS | NOT RUN |
| Custom Skies | Toggle; Sky color, Cloud color, Show sun, Show moon, Show stars, Sun and moon size, Resource-pack definition | Applies configured local sky/celestial settings and optional valid resource-pack definition | PASS | NOT RUN |
| Fullbright | Toggle; Gamma; Server-compatible mode guard | Raises only local gamma; remains disabled/blocked while Server-compatible mode is on | PASS | NOT RUN |
| Low Fire | Toggle; Fire height reduction | Lowers the first-person fire overlay by configured amount and restores it when disabled | PASS | NOT RUN |
| Hit Animation Tweaks | Toggle; Hurt flash intensity, Disable red hurt tint | Changes client-side hurt-flash intensity/tint and restores vanilla behavior when disabled | PASS | NOT RUN |
| Nametags | Toggle; Name color, Show own name | Styles rendered name tags without revealing entities through walls | PASS | NOT RUN |

## Required manual runtime pass

- [ ] Launch the supported Fabric 1.21.11 profile and confirm the mod loads without mixin errors.
- [ ] Exercise each module toggle and every option listed above; verify disable/reset behavior and config/profile persistence.
- [ ] Test HUD move/resize/snap/anchors at more than one GUI scale and after resizing the game window.
- [ ] Test title, multiplayer, singleplayer, pause, Options, and mod-menu navigation while checking for crashes and unreadable text.
- [ ] With a Windows player publishing SMTC metadata, verify idle → playing → paused → closed states, album art, progress, and transport commands.
- [ ] Confirm Media Player button clicks work in menus and HUD editor with the mouse free; verify F6/F7/F8 rebindings.
- [ ] Repeat with the curated performance pack and common Sodium/Iris combinations.

The manual pass requires a live Minecraft session and a user-selected Windows media player; it has not been performed in this build environment.
