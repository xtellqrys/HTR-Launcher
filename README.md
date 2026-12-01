# HTR Launcher

A premium, custom Minecraft launcher built with Tauri 2, React 18, TypeScript, and Vite.

## Quick Start

```bash
# Install dependencies
npm install

# Start development (Vite + Tauri)
npm run tauri:dev

# Build the app
npm run tauri:build

# Run type checking
npx tsc --noEmit

# Lint
npm run lint
```

## Friends-only access setup

The launcher is gated by a Cloudflare Worker and D1 database. Device IDs are SHA-256 hashes of the Windows MachineGuid plus a launcher-specific salt. Approved devices receive an Ed25519-signed token valid for 10 days; the app verifies it locally and can continue offline until it expires. While the app is running, it checks for revocation every five minutes.

### One-time Cloudflare setup

1. Create a free Cloudflare account and install Node.js. In PowerShell, open this repository's `access-server` folder and sign in:

   ```powershell
   cd access-server
   npx wrangler@latest login
   ```

2. Create the D1 database:

   ```powershell
   npx wrangler@latest d1 create htr-launcher-access
   ```

   Copy the returned database UUID into `database_id` in `access-server/wrangler.toml`, replacing `REPLACE_WITH_D1_DATABASE_ID`.

3. Generate an Ed25519 keypair:

   ```powershell
   node scripts/generate-access-keypair.mjs
   ```

   Copy the **public key** (64 hex characters) into `ACCESS_PUBLIC_KEY_HEX` in `src-tauri/src/access.rs`. Keep the **private key** (base64) in a password manager; do not save it in this repository or send it to anyone.

4. Set the Worker secrets. Wrangler prompts for each value; paste the private key for the first prompt and choose a long, unique admin password for the second:

   ```powershell
   npx wrangler@latest secret put TOKEN_PRIVATE_KEY
   npx wrangler@latest secret put ADMIN_PASSWORD
   ```

5. Apply the database schema and deploy the Worker:

   ```powershell
   npx wrangler@latest d1 migrations apply htr-launcher-access --remote
   npx wrangler@latest deploy
   ```

   Copy the deployed `https://...workers.dev` URL into `ACCESS_API_BASE_URL` in `src-tauri/src/access.rs` (without a trailing slash). Keep that URL and public key in sync with the deployed Worker.

6. Deploy again if you changed the Worker configuration or code. Open `https://YOUR-WORKER.workers.dev/admin`; the browser asks for Basic Authentication. Use username `admin` and the `ADMIN_PASSWORD` secret. Pending devices appear there; approve, deny, revoke, or delete them. Revocation is picked up by open launchers within about five minutes.

The admin password and signing private key belong only in Cloudflare Worker secrets. The key-generation script writes keys to the terminal only. Do not commit Worker credentials, `.dev.vars`, or private key files.

### Build Windows installers

After setting the database ID, public key, and Worker URL above, run these from the repository root in PowerShell:

```powershell
npm install
npm run tauri build -- --bundles msi --config src-tauri/tauri.installer.conf.json
npm run tauri build -- --bundles nsis --config src-tauri/tauri.installer.conf.json
```

The installers are created under:

- `src-tauri/target/release/bundle/msi/HTR Launcher_1.0.17_x64_en-US.msi`
- `src-tauri/target/release/bundle/nsis/HTR Launcher_1.0.17_x64-setup.exe`

The installer override disables only updater-artifact generation, so these commands do not need the separate Tauri updater private key. If you also want signed updater artifacts, omit `--config src-tauri/tauri.installer.conf.json` and set `TAURI_SIGNING_PRIVATE_KEY` (and its password if applicable) in your local PowerShell session. Never commit that signing key.

## Architecture Overview

This is a Tauri 2 + React 18 + TypeScript + Vite application for Minecraft launching. Key architecture decisions:

- **State Management**: Zustand persists settings, profile metadata, and account metadata; access tokens are not stored in localStorage
- **Device approval**: Rust verifies signed access tokens and gates every launcher Tauri command; the Cloudflare Worker manages approval and revocation
- **Screen Flow**: Onboarding -> Play, Profiles & Accounts, Textures, Mods, Skins, Servers, News, Settings, and About
- **Error Handling**: ErrorBoundary wraps root with friendly error recovery (copy/log diagnostics)
- **Theming**: Persisted Midnight, Aurora, Sunset, Mono, and Light palettes with a reduce-animations preference
- **Native services**: Rust/Tauri handles Mojang metadata, game downloads and launch, Java detection, account authentication, and resource-pack/mod file operations
- **Credentials**: Microsoft refresh tokens are stored in Windows Credential Manager

### Rebrand compatibility

The HTR Launcher rebrand intentionally keeps the existing Tauri identifier (`com.tan.launcher`), Zustand storage keys, and Windows Credential Manager service name. These identify the installed WebView data and saved credentials, so changing them would make existing profiles, settings, and sign-ins appear lost. Minecraft instances remain in the configured Minecraft game directory and are not moved. This project has no separate `Tan's Launcher` data folder to migrate; preserving these existing storage identities is the migration step.

## Core Stores (src/stores/)

- `useAppStore` - Global settings, logs, tab navigation, onboarding state
- `useAccountStore` - Microsoft and offline account metadata (tokens excluded from localStorage)
- `useVersionStore` - Version manifest fetching and selection
- `useProfileStore` - Game profile management (RAM, JVM args, resource packs)
- `useServerStore` - Locally persisted Java Edition server bookmarks
- `useTexturePackStore` - Texture pack validation, enabling/disabling
- `useMusicStore` - Background music player with volume/playback controls

## Screens (src/screens/)

| Screen | Key Features |
|--------|-------------|
| Play | Account and version selection, profile config, game launch, live launch log |
| Profiles | Create/edit/delete/select profiles, account/version assignment, RAM/JVM settings, and an embedded Accounts view |
| Settings | Themes, music, Java config, JVM arguments, RAM, game directory, advanced options |
| Textures | Install ZIP or folder resource packs, download by HTTPS URL, toggle in Minecraft options, and browse PacksMC |
| Mods | Installed-mod filtering, version metadata, enable/disable, replacement, uninstall, and local drag-and-drop |
| Find Mods | Popular Modrinth/CurseForge suggestions, compatible search, and version-specific installs |
| Servers | Add, edit, and remove server bookmarks; choose a server to join on the next launch |
| Skins | Preview the selected account's Mojang session skin and cape, with a UUID-based Steve/Alex fallback |
| News | Browse up to 12 announcements from the configured HTTPS JSON feed |
| About | App info, dependencies, license, diagnostics export |

## Tauri Commands (src/tauri-commands.ts)

Key commands for frontend interaction:

- `authenticate_microsoft` - Microsoft OAuth + PKCE, Xbox Live/XSTS, Minecraft ownership and profile verification
- `authenticate_mojang` - Migration guidance (legacy password authentication is retired)
- `authenticate_offline` - Username-only play
- `refresh_account` - Refresh Microsoft tokens from Windows Credential Manager
- `get_machine_id`, `request_access`, and `check_access` - Device identity and approval flow
- `launch_game` - Download verified Mojang files and launch Minecraft using the selected Java runtime; optionally join a validated server address and port
- `media_get_game_bridge` - Start an authenticated loopback bridge for Windows system media sessions
- `prepare_minecraft_version` - Prepare verified metadata, client, libraries, natives, and assets before selecting a version
- `detect_java` - Find Java installations
- `validate_texture_pack` - Check ZIP or folder resource packs and pack metadata
- `get_minecraft_directory` - Locate .minecraft folder
- Resource-pack, Fabric, CurseForge, and mod download commands - Native file operations and API access

## UI Updates

- Onboarding Microsoft PKCE sign-in, searchable Mojang release picker, native texture/music pickers, and live theme selection: `src/components/OnboardingOverlay.tsx`
- Music reset stops playback and clears the active custom track: `src/stores/appStore.ts` and `src/components/MusicPlayer.tsx`
- Windows system media detection and the Fabric in-game media player: `src/components/MusicPlayer.tsx`, `src-tauri/src/media.rs`, and `spotify-overlay/`
- Installed mod enabled state is persisted by moving JARs between `mods` and `disabled_mods`: `src/screens/ModsScreen.tsx`, `src/tauri-commands.ts`, `src-tauri/src/lib.rs`, and `src-tauri/src/downloads.rs`
- Play account card opens that dialog; the 1.21.11 release action fetches the official manifest and prepares the version before selecting it: `src/screens/PlayScreen.tsx`, `src/tauri-commands.ts`, `src-tauri/src/game.rs`, and `src-tauri/src/lib.rs`
- Play groups account, version, and profile selection; launch progress and retryable errors stay beside the primary action, and skin previews have explicit empty/loading/error states. Shared palette, typography, radius, and motion tokens live in `src/index.css` and `tailwind.config.js`.
- Navigation pages enter with a short opacity/transform transition using global motion timing tokens; the existing reduce-motion setting and the OS reduced-motion preference suppress decorative animation.
- The Play launch overlay receives native progress events for client/library/asset verification and Java startup. Windows Java processes use `CREATE_NO_WINDOW` and startup output is retained in the selected Minecraft directory's `logs/` folder.
- Java stdout and stderr are piped into the in-app Launch Log while also being written to the game directory's startup log files. The current Microsoft access token is redacted before either output is saved or emitted.
- Settings can keep the launcher open, minimize it, or hide it to the system tray after Minecraft has successfully started. The tray menu and a left click restore the launcher.
- The Servers page stores bookmarks locally and lets a player select a server for the next launch. Minecraft receives the native `--server` and `--port` launch arguments; invalid hostnames, IP addresses, or ports are rejected in both the UI and Rust backend. A failed launch keeps the selected server available for retry.
- Launcher palettes and the reduced-motion preference are persisted with settings. Legacy `default`/`neon`/`cosmic` settings are normalized to Midnight/Aurora/Sunset during store migration.
- The sidebar can collapse to a 72px icon rail, with back/forward navigation and breadcrumbs. The Play page uses a restrained launch hero and can show up to three announcements from a user-configured HTTPS JSON feed.
- Palette checks against WCAG AA: subtle text on the elevated surface is 4.99:1, primary on its muted selection surface is 5.96:1, semantic success/warning/danger pairs are at least 5.63:1, and the strong border on the elevated surface is 3.20:1 for non-text contrast.
- Java, JVM arguments, and RAM controls are in Settings: `src/screens/SettingsScreen.tsx`; profile-specific arguments and memory remain attached to the active profile.
- Performance settings include Balanced, Max FPS, and Low-end PC G1GC presets, plus a native system-memory/CPU check and a conservative maximum-RAM recommendation. Custom GC arguments take precedence. These presets tune garbage collection only; they do not promise a specific FPS gain.
- Profiles and account management share one navigation destination; the Profiles screen uses a compact profile list and includes a Minecraft Accounts tab with explicit offline-account status.
- Appearance settings include the theme gradient, a black gradient, and a two-color custom gradient.
- Configure the Play-page announcement URL in Settings. The response must be a JSON object with an `items` array (up to 50 entries); each item requires non-empty `title` and `description`, plus an HTTPS `imageUrl`. Optional `url` and `publishedAt` fields provide an external link and date. The feed host must allow CORS requests. The launcher shows explicit loading, empty, and error states and displays the first three entries.
- The News page uses that same feed and displays up to 12 items. The Skins page previews the active account's current Minecraft skin/cape and links to the official profile site; skin uploads and a local skin library are not provided.
- Mods separates catalog, search results, and installed files; loading and directory errors remain visible with retry where available.
- The persistent bottom media rail can control Windows system media sessions or play local audio files.
- The main window minimum width is 900 px; shared interface tokens are in `src/index.css` and `tailwind.config.js`.
- Native mod drag-and-drop UI and copy/validation: `src/screens/ModsScreen.tsx`, `src/tauri-commands.ts`, `src-tauri/src/lib.rs`, and `src-tauri/src/downloads.rs`

## UI Components (src/components/)

- `ErrorBoundary` - Catches runtime errors, shows reset/copy/log options
- `AppShell` - Top bar (brand + status), sidebar, content area, launch log, music player
- `Sidebar` - Tab navigation with account status display
- `TopBar` - Window controls, online status, launch indicator
- `LaunchLog` - Live logging with filtering and copy-all functionality
- `MusicPlayer` - Windows system-media controls and local-file playback
- `OnboardingOverlay` - Cold start flow: account → version → texture pack → music

## Configuration

- `tauri.conf.json` - App identity, window settings, plugin security, CSP
- `tailwind.config.js` - Design tokens, custom colors, typography, animations
- Project defaults live in `src/stores/appStore.ts` initial state

## Authentication and Configuration

The Play, onboarding, and Accounts Microsoft buttons call the native OAuth implementation, which opens the system browser and uses authorization-code flow with PKCE and a localhost callback. A public client ID is included in the native launcher; developers can override it with `TANLAUNCHER_MICROSOFT_CLIENT_ID`. A client secret must never be embedded in the app. Provider and configuration errors are shown in the UI.

An Entra app registration alone is not sufficient for Minecraft Java authentication. Minecraft Services must also approve the launcher's client ID through the [Java Edition Game Service API review](https://aka.ms/AppRegInfo). Until approval, Microsoft OAuth and Xbox sign-in may succeed, but Minecraft Services will reject the app with `403 Invalid app registration`. This is a service-side approval requirement; changing Xbox credentials or copying another launcher's client ID will not fix it.

On Windows, refresh tokens are stored in Credential Manager. Mojang accounts have migrated to Microsoft; password authentication is intentionally not sent to retired Mojang endpoints. Offline profiles are for local/offline play and are not authenticated for Minecraft online services.

Before launch, the selected Java runtime is checked against the version's required major version. If Java exits during the first five seconds, the launcher reports the exit status; captured output is saved under `<gameDir>/logs/tanlauncher-launch.stdout.log` and `<gameDir>/logs/tanlauncher-launch.stderr.log`.

## System Media and Local Music

The media rail reads Windows System Media Transport Controls sessions directly. It can show metadata and artwork and send supported play/pause, previous, next, and seek commands for the active session, including compatible desktop players, browsers, and VLC. No Spotify API, Developer App, client ID, OAuth flow, Spotify account, or Premium subscription is required. When multiple sessions are available, the source picker lets the user choose one; unsupported platforms show a clear Windows-only status.

Local audio tracks can also be added through the native file picker and played from the same rail. When launching the supported Fabric 1.21.11 profile, the launcher starts an authenticated loopback bridge for the in-game Media Player module. It sends metadata, playback position, and album artwork to the mod and accepts controls for the selected system session. The mod polls once per second, caches unchanged artwork, and shows an idle state when no Windows media session is available. Enable **Media Player** in HTR Client → Mods to show it; choose Compact or Full layout in its options. Default keybinds are **F6** (previous), **F7** (next), and **F8** (play/pause); rebind them in Minecraft Controls. Other operating systems and Minecraft versions are not supported by this bridge.

For Minecraft 1.21.11, launch a Fabric Loader profile. HTR Client Mod is installed into that profile's `mods` folder automatically and receives optional `config/tansclient/launcher.json` metadata plus `config/htr-theme.json`. The theme file synchronizes the selected launcher palette's primary/accent/background colors, gradient endpoints, corner radius, Minecraft font identifier, and blur availability into the mod's shared UI theme at startup. The in-game module menu opens with **Right Shift** or the **HTR Client** button on the pause screen. In HTR Client → Settings → **Edit in-game theme**, users can set primary, accent, background colors, and corner radius; the custom palette applies live and persists in `config/tansclient/theme-override.json`. Choose **Use launcher theme** to remove the override and return to launcher-supplied colors. The mod retains its existing Fabric ID and config namespace for upgrade compatibility.

The theme font identifier supports Minecraft's built-in `minecraft:default` and `minecraft:uniform` fonts plus the bundled Inter font. Inter's resource definition includes a vanilla fallback, and runtime validation falls back to Minecraft's default font if the custom font cannot load. Theme blur availability works together with the in-game blur preference, and blur strength remains controlled by Minecraft's Video → Menu Background Blur setting. The supplied HTR logo has a transparent-background PNG version at `spotify-overlay/src/main/resources/assets/tansclient/textures/gui/htr-client-logo.png`.

HTR Client uses a centered, translucent panel capped at 1180 × 820 logical pixels, with a dynamic sidebar, compact module cards, one-line descriptions, hover tooltips, and a draggable scrollbar. Settings, Profiles, Theme, and Waypoints use wrapped text and a clipped, scrollable content area. Module cards use bundled Lucide icon atlases at 24px and 48px; see [the icon credits](spotify-overlay/ICON_LICENSES.md). Icons are tinted locally and no icon network requests occur at runtime. The top-level tabs include Mods, Settings, Profiles, Theme, and Waypoints. Module browsing supports search, favorites, category filters, and a persisted alphabetical/category sort order. Categories include HUD, Combat/PvP, Utility, Visual, and Performance (the real particle-density module appears in both Visual and Performance). Module options include search, sliders, dropdowns, color selection by hex or palette, and a reset action for each setting. UI tokens, text layout helpers, shared button rendering, and the module icon map are in `spotify-overlay/src/main/java/com/tanlauncher/tansclient/ui/`. The native Options screen and its category screens remain in place; themed buttons use a single flat fill, and the HTR settings shortcut and Done button are positioned above the in-game hotbar. The title and pause screens keep vanilla-style action arrangements. The title screen uses the HTR logo, account chip, stacked launch actions, Theme/Skins shortcuts, and a fade-in. The multiplayer screen keeps Minecraft's native server entries and actions while adding live search and persistent pinned favorites in `config/tansclient/server-favorites.json`. The singleplayer screen keeps native world loading and warnings, retains Minecraft's search, and adds last-played, name, and filesystem-creation-time sorting. The loading overlay remains native. **HTR Client → Settings → Customize game UI** controls theme tint, optional Minecraft menu blur, screen text scale and shadow, and Minecraft's built-in Unicode font option. Blur strength follows Minecraft's Video → Menu Background Blur setting. Disable the screen theme to restore vanilla menu colors. The optional FPS benchmark samples actual world-render frame durations for 30 seconds, reports average FPS and a slowest-one-percent frame-time estimate, and retains the latest two results locally in `config/tansclient/performance-history.json`. Use the same world, location, and graphics settings when comparing runs; results will vary by scene and system.

Implemented HUD modules include FPS, CPS, Clock, Memory, Key Strokes, Coordinates, Day Counter, Direction HUD, Armor Status, Potion Effects, Potion Counter, Item Counter, Ping, Server Address, Reach Display, Combo Counter, Cooldowns (including pearl, chorus fruit, shield, and totem), Scoreboard, Titles, Attack Indicator, View Angles, Saturation, and Media Player. Combat/PvP modules use server-confirmed hit events where applicable. Visual modules include Crosshair, Hit Color, Hit Animation Tweaks, Low Fire, Custom Cursor & Scroll, Nametags, Particle Changer, Time Changer, Custom Skies, and Fullbright. Hit Animation Tweaks scales the hurt flash and optionally removes its red tint. Low Fire lowers the first-person fire overlay, with an adjustable offset. Custom Cursor & Scroll offers arrow/crosshair/dot cursors and a scroll multiplier in HTR lists. Nametags does not enable visibility through walls. Fullbright only raises the local gamma setting; it is disabled by default and blocked while **Server-compatible mode** is on. Check each server's rules before disabling that safety setting. Utility modules include smooth Zoom, Freelook, Toggle Sneak/Sprint, Waypoints, Tab Editor, Chat, Nick Hider, and Screenshot Helper. Freelook is disabled by default, is blocked while Server-compatible mode is enabled, and may be prohibited by server rules; the default freelook key is **V**. Screenshot Helper uses Minecraft's screenshot API and can show/hide the capture confirmation. **HTR Client → Settings → Manage HTR keybinds** rebinds the menu, HUD editor, zoom, freelook, and screenshot actions; the screenshot helper defaults to **F9**. The FPS Preset module can temporarily reduce Minecraft particle quality and restores the prior option when disabled; it does not promise a specific FPS gain. ReplayMod was removed from the module catalog because this build does not implement it; it is not shown as a placeholder. Nick Hider replaces your own name in chat, the player list, scoreboard-formatted names, and rendered entity name tags. Waypoints support world/dimension scoping, in-world beam and label rendering, editable marker colors and icons, and optional automatic death markers. Custom Skies accepts optional JSON definitions from active resource packs; enter a resource ID such as `example:skies/custom.json` (file `assets/example/skies/custom.json`) in the module's Resource-pack definition setting. Supported fields are `skyColor`, `cloudColor` (`#AARRGGBB`), `showSun`, `showMoon`, `showStars`, and `celestialSize` (0.5–2.0). Chat supports sizing, background opacity, timestamps, retained-history limits, duplicate-message compaction, text-shadow control, and optional unlimited history. Reach Display uses server-confirmed damage events; Ping reads the connection's existing latency value. Exhaustion is not exposed by Minecraft's public food API in this target, so Saturation currently shows saturation only. Motion Blur, Color Saturation, 1.7 Visuals, Shulker Preview, Scrollable Tooltips, and Pack Organizer remain unavailable and are not exposed as working modules. The launcher performance-pack installer remains a separate opt-in feature. The in-game title account chip displays the active Minecraft username; Minecraft account switching remains in the launcher. Module settings and HUD positions are stored in `config/tansclient/modules.json`; **Default**, **PvP**, **Minimal**, and custom HUD profiles are stored in `config/tansclient/hud-profiles.json`. The HUD editor opens from the HTR module menu or with **Right Alt**. It supports grid and edge/element snapping, anchor-relative movement, corner-handle and scroll resizing, arrow-key nudging, show/hide, reset, and profile create/rename/duplicate/delete plus clipboard JSON import/export. HUD elements share opacity, tint, background color/mode, corner radius, and Minecraft default/uniform font settings. Per-element blur is intentionally not offered: the target GUI API exposes whole-screen blur, not safely clipped HUD-element blur, so the editor does not present a nonfunctional control.

The Fabric project and Gradle wrapper are in `spotify-overlay/`. Build and test the remapped jar with `spotify-overlay\\gradlew.bat test build`; it produces `spotify-overlay\\build\\libs\\tansclient-0.1.0+mc1.21.11.jar` (the legacy artifact name is retained for compatibility). Copy that generated jar to `src-tauri\\resources\\tansclient-0.1.0+mc1.21.11.jar` before building the launcher so the native launcher embeds the matching HTR Client Mod. The compact navigation, announcement feed, and Play-page launch layout are implemented in `src/components/Sidebar.tsx`, `src/components/LauncherNews.tsx`, and `src/screens/PlayScreen.tsx`.

The Phase 7 automated results and per-module runtime checklist are in [`spotify-overlay/TEST_CHECKLIST.md`](./spotify-overlay/TEST_CHECKLIST.md). Build checks pass, but the manual Minecraft/SMTC runtime pass remains outstanding.

CurseForge browsing and version downloads require a developer API key in `CURSEFORGE_API_KEY`. Keep it in the native process environment; never add it to frontend code or bundle assets. Modrinth and Fabric metadata do not require a key.

Optional PowerShell setup for local CurseForge development:

```powershell
$env:CURSEFORGE_API_KEY = "<your-CurseForge-key>"
npm run tauri:dev
```

## Resource Packs and Mods

### Pause and Options screens

The pause screen keeps the vanilla-style action order: Back to Game, Advancements and Statistics, HTR Client, Options and HTR Options, Open to LAN, and Save and Quit. The native Options screen and its category screens remain in place; a small HTR settings shortcut opens the HTR settings hub for HTR Client, theme editing, game UI settings, and the vanilla-look toggle. Shared button, slider, text-field, and screen theming remains controlled by the vanilla-look preference. Right Shift opens HTR Client from in-game.

Resource packs are copied into the active game's `resourcepacks` folder and their enabled state is written to that game's `options.txt`. ZIP packs and folders containing `pack.mcmeta` are supported.

The Mods page manages installed files: search, Open Mods Folder, enable/disable, uninstall, and local drag-and-drop. Find Mods contains Modrinth and CurseForge search plus cached popular suggestions. Each install opens a version dialog with supported game versions/loaders, file history, release-channel and profile-mismatch warnings, and required-dependency selection. Downloads are checksum-verified when the provider supplies SHA-1 or SHA-512 metadata; selected source/version details are stored locally so known installs can be changed later. CurseForge results and file versions use the native API client and require `CURSEFORGE_API_KEY`. Adding local mod JARs automatically installs/selects Fabric. Launching with enabled JARs on a vanilla profile is blocked with an explanation instead of silently starting without mods.

Find Mods includes an opt-in performance pack installer. Before installation, it checks each project's current Modrinth license metadata and selected Minecraft/Fabric compatibility, then opens the same version-selection and license-confirmation flow used by individual mods. The curated list excludes projects without a compatible release or verifiable license metadata; it is not installed automatically during game launch.

Build the Fabric project with `spotify-overlay\\gradlew.bat test build`. The generated JAR is embedded into the launcher at `src-tauri\\resources\\tansclient-0.1.0+mc1.21.11.jar` before `npm run tauri:build`.

## Release scope and remaining work

- The signed updater checks for a newer release on startup and prompts before downloading/installing it. Release artifacts are built by `.github/workflows/release.yml`; push a `v<version>` tag matching `src-tauri/tauri.conf.json` to trigger a draft GitHub Release. Publish the draft to make its generated `latest.json` available to the configured endpoint.
- Before enabling the release workflow, add GitHub Actions secrets `TAURI_SIGNING_PRIVATE_KEY` (the private key file contents) and `TAURI_SIGNING_PRIVATE_KEY_PASSWORD` (empty if the key has no password). Never commit or share the private key. The generated key files under the workspace's `~/.tauri/` directory are ignored by Git.
- The Windows MSI and NSIS installers build with `npm run tauri:build`; updater builds additionally require `TAURI_SIGNING_PRIVATE_KEY` and, when applicable, `TAURI_SIGNING_PRIVATE_KEY_PASSWORD` in the build process environment.
- After Minecraft starts, the launcher can stay open, minimize, or hide to the system tray; the tray menu and left click restore it.
- News, server bookmarks/direct server launch, account skin/cape previews, and PNG skin uploads to the selected Microsoft Minecraft account are implemented.
- The Fabric client currently targets Minecraft 1.21.11. The title, pause, and Options flows use vanilla-style layouts; the native Options categories and loading overlay remain native. The world-selection and multiplayer screens preserve native world/server data and actions. HTR themes menu backgrounds, buttons, text fields, and screen text. Forge and NeoForge builds are not included.
- Theme synchronization covers the five launcher palettes and corner radius. The in-game custom color/radius editor and menu tint/blur/text controls are implemented; Inter is bundled with a vanilla default-font fallback. The in-game benchmark compares average FPS and 1% low estimates across up to two local runs; it is not an automated before/after comparison of performance settings.
- Several optional modules remain unavailable, including Motion Blur, Color Saturation, 1.7 Visuals, Shulker Preview, Scrollable Tooltips, and Pack Organizer.
- Only the performance-mod projects with a compatible release for the selected version are offered; compatibility and license availability can change upstream.

## Music Workflow

1. Select an audio file through the native file picker
2. Playback supports common formats such as `.mp3`, `.ogg`, and `.wav`
3. Volume, mute, and auto-pause preferences are persisted
4. Playback controls remain available across navigation

## Debugging & Diagnostics

- Live launch log in sidebar with filtering by level (info/warn/error/debug)
- Diagnostics export saves logs and settings as JSON
- ErrorBoundary copies error details to clipboard on request
- `tsc --noEmit` and `cargo check` must pass with zero errors

## Verification Notes

- `npm run build` runs TypeScript checks and produces the Vite bundle.
- `cargo fmt -- --check` and `cargo check` validate the Rust backend.
- `npm run tauri:build -- --no-bundle` validates the release application and embedded mod without creating an installer.
- `.github/workflows/ci.yml` runs frontend, Rust, and Fabric validation on pushes and pull requests targeting `main`; it does not require signing secrets or publish release artifacts.
- A live Microsoft sign-in requires the application ID described above. CurseForge browsing and file-version downloads additionally require its API key.
- Minecraft game launch requires a supported Java runtime and a valid account; offline profiles cannot join authenticated online servers.