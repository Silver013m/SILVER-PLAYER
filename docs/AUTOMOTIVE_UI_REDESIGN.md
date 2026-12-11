# SILVER PLAYER — Automotive UI Redesign

## Approved visual direction

- Primary style: Automotive / digital cockpit.
- Design blend: Peugeot 405 Reborn + Performance Mode.
- Palette: deep black, metallic silver, restrained gold accents.
- Visual character: premium, mechanical, precise, sporty; not neon-heavy.
- Layout: responsive Compose layouts for compact phones, larger phones, portrait and landscape.

## Design tokens

| Token | Value | Use |
|---|---|---|
| Background | #07090B | App canvas |
| Surface | #111519 | Main panels |
| Raised surface | #1B2228 | Cards and controls |
| Silver | #C7CDD2 | Primary text and metallic borders |
| Muted silver | #7F8991 | Secondary text |
| Gold | #D6A84B | Active state, progress, key actions |
| Gold highlight | #F2D58A | Selected control highlight |
| Divider | #30383E | Subtle separators |
| Danger | #E36B68 | Destructive/error state |

## Screen direction

1. **Home / Digital Cockpit** — SILVER PLAYER wordmark, compact greeting, featured current track, quick tiles for Music, Radio and Drive, and a persistent mini-player.
2. **Now Playing / Performance Mode** — prominent artwork, track and artist, scrubber, large play/pause control, previous/next, shuffle/repeat, and optional lightweight visualizer.
3. **Music Library** — search, Songs/Albums/Artists/Playlists filters, compact track rows, favorites and playlist actions.
4. **Radio** — online station list with clear loading, empty and error states.
5. **Car Dashboard** — high-contrast driving layout with large playback controls and minimal distraction. Do not imply that the app reads vehicle speed or vehicle telemetry unless a real integration exists.
6. **Themes** — retain all existing themes and add the Peugeot 405-inspired Automotive theme as a selectable option.
7. **Settings / Tools** — retain Smart Crossfade, Auto Volume Leveling, appearance, notifications and existing settings.

## Navigation

Keep the existing app destinations and behaviors. Present the primary destinations as Home, Music, Radio, Drive and Settings/More where the existing navigation model permits. Do not remove access to playlists, history, queue, Road Trip or the Dynamic Visualizer.

## Responsive and accessibility requirements

- Use available-width constraints; avoid fixed screen-sized layouts.
- Keep controls comfortably tappable and prevent text clipping at compact widths.
- Support portrait and landscape without losing core controls.
- Respect system font scaling where practical.
- Maintain readable silver-on-black contrast; gold is an accent, not body text.
- Keep motion subtle and avoid expensive blur, shader or always-running animation effects.

## Explicitly out of scope

- SILVER AI DJ
- Smart Lyrics
- SILVER SOUND LAB
- Heavy equalizer / bass-boost processing

These removed features must not be reintroduced as part of the redesign. Existing playback, offline library, online playback/radio, playlists, favorites, Smart Crossfade, Auto Volume Leveling, themes, Car Dashboard, Road Trip, widget and Dynamic Visualizer must remain available.

## Delivery and validation

- Implement on `feature/automotive-ui-redesign`, based on `feature/silver-player-next`.
- Preserve the existing draft PR and do not merge automatically.
- Run Gradle build, lint and unit tests after UI changes.
- Do not produce or deliver an installable APK unless explicitly requested.
