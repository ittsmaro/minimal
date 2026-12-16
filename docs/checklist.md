# Minimal — the consolidated checklist

Every feature from his four screenshots, grouped by the ten phases. Status is against the
shipped build (1.3.0). `[x]` done, `[~]` partial, `[ ]` not started.

## 1. Foundation
- [x] Kotlin + Jetpack Compose shell, one WebView per tab
- [x] Tabs: create, close, switch, per-tab back/forward and scroll state
- [x] Bottom pill that morphs into the address bar (motion measured from his clip)
- [x] Address bar: type a URL or a search, per-tab back
- [x] Dark mode: system / light / dark, true black
- [x] Arabic and English, RTL, IBM Plex Sans Arabic
- [x] Back: page history, then previous tab, then exit

## 2. Filtering
- [x] Domain blocking (OISD Small + EasyList hosts, 125,603 domains)
- [x] Path rules, third-party rules, `$popup`, `@@` exceptions, wildcards, `$domain=` scoping
- [x] Cosmetic rules injected at document start, so a hidden element never flashes
- [~] Cookie-consent banners: hidden only where a generic EasyList selector happens to match.
      The dedicated cookie and annoyances lists are not shipped yet.
- [~] "Open in app" overlays: same — covered only by generic cosmetic selectors
- [ ] HTTPS-only mode with a warning instead of a silent insecure load

## 3. Navigation
- [x] Visual tab switcher with page stills, staggered entry, swipe to close
- [x] Private tabs: no history, no cache, no storage written; cookies and storage swept when
      the last private tab closes (WebView has one data directory, so this is the honest
      version of private rather than a separate sandbox)
- [x] Find in page, in the bar area, with match count and next/previous
- [x] Request desktop site
- [x] Search engine choice: DuckDuckGo, Google, Bing, Brave
- [x] Custom homepage
- [ ] Reopen a closed tab
- [ ] Pull to refresh

## 4. Downloads
- [x] Ask before downloading, with name and size
- [x] Manager screen with six filters and per-item actions
- [x] Pause and resume, validated against ETag / Last-Modified
- [x] Four parallel Range connections, single-stream fallback
- [x] Notification with speed and time remaining, opens the list
- [x] Folder of his choosing, with revocation handling
- [x] File uploads from pages via `onShowFileChooser` and the ActivityResult API
- [ ] Camera capture for image inputs
- [ ] Upload progress

## 5. UI and input
- [x] Bottom bar, thumb reach
- [x] Share page
- [ ] Address-bar gestures (swipe to switch tabs, long-press for actions)
- [ ] Configurable toolbar buttons
- [ ] QR scanner
- [ ] Voice search
- [ ] Page translation

## 6. Reading and media
- [~] Forced dark on sites: algorithmic darkening is on for pages that do not have their own
      dark mode. A real force-dark for sites that do is not built.
- [ ] Reader mode with text-to-speech
- [ ] Text reflow on zoom
- [ ] Picture-in-picture for video
- [ ] Background audio that survives the screen locking
- [ ] Fullscreen video (`onShowCustomView` / `onHideCustomView`, orientation unlock, bars hidden)

## 7. Privacy
- [x] Private tabs (see phase 3)
- [ ] Biometric lock on the app, covering private tabs
- [ ] Auto-wipe on exit: history, cookies, cache, as an option
- [ ] Camera, microphone and location permission handling from pages (`onPermissionRequest`)
- [ ] Clear browsing data screen

## 8. Performance
- [x] Autoplay blocked by default (`mediaPlaybackRequiresUserGesture`)
- [ ] Data saver: no images or media on mobile data, with per-site exceptions
- [ ] Block heavy images

## 9. Tablet
- [~] `resizeableActivity` is on, so the window resizes instead of letterboxing
- [ ] Tab strip instead of the pill on wide screens
- [ ] Sidebar layout for tablets and foldables

## 10. Extensions
- [ ] Userscript engine: `@match`, `@include`, `@grant`, `@run-at` document-start and document-idle
- [ ] Custom blocklists: import his own domains and rules, and disable built-in lists

## Out of scope, agreed with him
- A custom rendering engine (bundling Chromium: a 200 MB app)
- Desktop Chrome extensions
- Device fingerprint randomisation

## Known gaps in the shipped build, unrelated to a phase
- No test can prove how the motion feels, or that a real download lands in the folder he
  picked; both need his phone.
- R8 is off: the release build does not finish inside the build environment here.
