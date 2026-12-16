# Minimal — the consolidated checklist

Every feature from his four screenshots, grouped by the ten phases. Status is against the
shipped build (2.0.0). `[x]` done, `[~]` partial, `[ ]` not started.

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
- [x] Cookie-consent banners: EasyList Cookie shipped. 40,932 generic selectors plus 39,106
      sites with their own rules, injected at document start and per site (1.4.0)
- [x] "Open in app" overlays: EasyList Annoyances shipped in the same pass (1.4.0)
- [x] HTTPS-only: every http navigation is tried over https first; http loads only for a host
      that actually failed over https (1.4.0). No warning banner yet.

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
- [x] Forced dark on sites: algorithmic darkening plus real `setForceDark`, so a site with its
      own light theme is darkened too (1.6.0)
- [x] Reader mode with text-to-speech, using the system TTS engine (1.7.0)
- [ ] Text reflow on zoom. Out of scope as asked: WebView has no reflow-on-zoom API. The
      nearest thing is laying the page out at device width, which changes how desktop sites
      look, so it is not worth doing silently.
- [x] Picture-in-picture for video: leaving the app during fullscreen video puts it in a PiP window (1.7.0)
- [~] Background audio: nothing pauses the WebView on the way out, so audio continues (1.7.0).
      Whether it survives the screen locking needs his phone to confirm.
- [x] Fullscreen video (`onShowCustomView` / `onHideCustomView`, system bars hidden) (1.5.0)

## 7. Privacy
- [x] Private tabs (see phase 3)
- [x] App lock, using the device's own credential (PIN, pattern, password or the biometric
      behind it), covering private tabs too (1.7.0)
- [x] Auto-wipe on exit: history, cookies and cache cleared when he leaves, as an option (1.7.0)
- [x] Camera, microphone and location permission handling from pages (`onPermissionRequest`
      and `onGeolocationPermissionsShowPrompt`, answered through the Android runtime permission) (1.5.0)
- [x] Clear browsing data, in settings (1.7.0)

## 8. Performance
- [x] Autoplay blocked by default (`mediaPlaybackRequiresUserGesture`)
- [x] Data saver: no images over the network on mobile data, with a per-site exception (1.8.0)
- [x] Block heavy images: covered by the data saver, which blocks network images entirely (1.8.0)

## 9. Tablet
- [~] `resizeableActivity` is on, so the window resizes instead of letterboxing
- [x] Tab strip instead of the pill on wide screens (600dp and up) (1.9.0)
- [x] The pill drops its tab button while the strip is showing, so the same control is not
      on screen twice (2.0.0)
- [ ] Sidebar layout for tablets and foldables: not built by choice. The strip already uses
      the extra width, and a second rail would fight it for the same edge.

## 10. Extensions
- [x] Userscript engine: `@match` / `@include` decide where a script runs, `@run-at` picks
      document-start (registered through `addDocumentStartJavaScript`) or document-idle;
      `@exclude` is honoured, and `@grant` is read but a userscript cannot be handed elevated
      access, so it runs with the page's own permissions (2.0.0). A script added, switched off
      or deleted takes effect in new tabs.
- [x] Extensions screen: each installed script with its match and run point, an on/off switch
      and delete (2.0.0)
- [~] Custom blocklists: his own list by URL or pasted, hosts lines and Adblock lines, wildcard
      path rules, merged into the same blocking path as the built-in lists (2.0.0). Switching a
      built-in list off is not built: the built-in ruleset ships as one asset.

## Out of scope, agreed with him
- A custom rendering engine (bundling Chromium: a 200 MB app)
- Desktop Chrome extensions
- Device fingerprint randomisation

## Known gaps in the shipped build, unrelated to a phase
- No test can prove how the motion feels, or that a real download lands in the folder he
  picked; both need his phone.
- R8 is off: the release build does not finish inside the build environment here.
- A userscript's timing and a third-party blocklist's real effect both depend on the site and
  the list; they need his phone to confirm on the sites he actually uses.
