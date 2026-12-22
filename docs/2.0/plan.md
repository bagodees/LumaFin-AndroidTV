# LumaFin Android TV 2.0: a fully custom app

Plan approved December 22, 2026. The version list with features is in [ROADMAP.md](../../ROADMAP.md); this page keeps the reasoning.
Decisions taken: 2.0 launches as the new interface on the proven playback engine; formats a device can't decode go to
the server for audio conversion first; legal review only before any licence change.
Direction (accepted for planning): replace step by step, don't start over. Every screen is rebuilt in Compose for TV on
the shared `core/` and `design/` modules. Playback stays on the proven code until our own engine passes the same device
tests. Same package (`io.github.bagodees.lumafin`) and signing key, so users just update. The Jellyfin-derived code goes
last.

"Not reliant on Jellyfin" here means no code from the jellyfin-androidtv app. LumaFin stays a client for Jellyfin
servers, and the Jellyfin Kotlin SDK (LGPL-3.0, a library) can stay; see Licensing.

---

## 1. What is still upstream code

Measured on `lumafin-1.3` (715e709dc): 73,000 lines of Kotlin/Java in `src/main` (621 Kotlin + 36 Java files), plus 38
XML layouts. Files LumaFin added hold 16,600 lines (22 %). Most of the rest are upstream files, many heavily edited by
us, which still counts as derived code. 71 files use Leanback; 231 use Compose (upstream's newer settings and player
pieces are Compose too, so Compose doesn't mean ours).

| Area | Lines | In files we added | What it is | Replace risk |
|---|---|---|---|---|
| Playback UI and control (`ui/playback`, `ui/player`) | 11,900 | 11 % | PlaybackController, VideoManager (Java), Leanback overlay, transport glue, audio now playing, next-up, scrub previews, our passthrough/audio-clock fixes | **High**: every Dolby, passthrough, resume and Fire Stick memory fix lives here |
| Playback modules (`playback/core`, `jellyfin`, `media3/*`) | 4,700 | ~0 % | Upstream's newer player engine: queue, media session, Jellyfin stream resolver | High (tied to the above) |
| Settings (`ui/settings`) | 9,400 | 35 % | ~100 screens (upstream Compose base + our pages) | Low per screen, large in volume |
| Browsing and libraries (`ui/browsing`) | 5,600 | 24 % | Grids, tabbed library pages, genres, recordings/schedule (several Java Leanback fragments) | Medium |
| Utilities (`util`) | 4,800 | 12 % | Image URLs, time formatting, key handling, stream helper (Java) | Low–medium (a lot of shared glue) |
| Details (`ui/itemdetail`) | 3,600 | 21 % | FullDetailsFragment (Java, 1,400+ lines), item lists, music favorites | Medium–high (theme music, resume, track pickers hang off it) |
| Home (`ui/home`) | 3,600 | 57 % | Our side-menu shell and rows on upstream's row adapters | Medium |
| Preferences (`preference` + module) | 3,100 | 42 % | Preference keys and stores | **Must keep the same keys** so settings survive the update |
| Item handling, presentation, cards, base UI | 7,200 | ~13 % | ItemRowAdapter (Java), ItemLauncher, presenters, card views, base Compose widgets | Medium (everything leans on these) |
| Startup, sign-in, auth (`ui/startup`, `auth`) | 3,500 | 13 % | Server discovery, sign-in, Quick Connect, session restore | Medium (losing sign-in on update is the worst outcome) |
| Live TV (`ui/livetv`, guide classes in `ui/`) | 3,300 | ~5 % | Guide grid, TvManager, program popups, record dialogs: mostly Java Leanback | **High**, and the owner's server has no Live TV library right now |
| Integration and background (`integration`, `di`, `data`, telemetry) | 4,000 | ~30 % | Android TV home channels and launcher rows, socket handler (remote control), media session, DI, crash reports | Medium |
| Our own features already | ~3,000 | 100 % | Setup, Fits tonight, PIN, Seerr pages, diagnostics | Low: move onto core/design as they are |

Build files (`buildSrc`, Gradle setup) also come from upstream.

## 2. What the phone app's core/design gives us

Today `core/` is only Seerr (client, details) and Top Rated (537 lines). `design/` is only color, radius and spacing
tokens (233 lines). Both are identical in the two repos. The phone app's own data layer (session, items, playback info,
Fits tonight) sits in its `app/` module, not in core.

Usable now: Seerr and Top Rated logic, and the brand tokens.

What core needs before it can serve TV (each one is a move from the phone app plus TV needs, agreed with the phone app):
1. **Session and servers**: server list, saved accounts, token storage, Quick Connect, session restore. It must read
   the TV's existing stored accounts, so the update keeps everyone signed in.
2. **Library data**: repositories for items, Continue Watching/Next Up, latest, libraries, collections, genres, people,
   search, with one in-flight-aware cache. Today the TV fetches user views 3 times on start.
3. **Playback info**: device profile, stream/transcode decisions, track choice, resume and progress reporting. The phone
   and TV need different device profiles (passthrough, DV, low-memory Fire Stick).
4. **Shared feature logic**: Fits tonight, PIN rules, theme-music choice, Seerr requests, image URL building.
5. **Settings model**: a preference store that keeps TV's current keys and values.
6. **Design**: TV components in `design/` (focusable cards, rows, side menu, dialogs, focus outline, accent themes,
   type scale for 10-foot viewing). The phone keeps its Material components. Tokens are shared; components may split
   into `design/` (shared) and `design-tv/`.

With the phone app: agree the core API and who moves what, so neither repo forks core. Rule: core changes land in
both repos in the same batch.

## 3. Order of replacement (each step ships on its own)

Each step replaces whole screens. The old screen stays behind a setting for one release where that's practical, then
it's removed. Each release goes through the usual test build → Sony/emulator pass → stores.

| Step | Version | What changes for users | Notes |
|---|---|---|---|
| A. Foundation | 1.4 | Nothing visible, except faster start | Core data layer (session, items, cache) under the current screens. New `io.github.bagodees.lumafin.tv` package and a Compose navigation host. Provenance tracking (see 5). TV components in design. |
| B. Home and browsing | 1.5 | New Home, library pages, search, Fits tonight on the new stack | Old Home kept behind a setting for one release (the condition in #94). |
| C. Details | 1.6 | New movie, series, season, episode, person, collection and Seerr pages | Folds in #91 (series/season browsing). Track pickers and theme music move over. First half of #118 (Back and resume). |
| D. Settings, setup, accounts | 1.7 | New settings and sign-in screens | Same preference keys. Sign-in migration tested on every upgrade path (1.2.x, 1.3, 1.6). PIN and Who's watching? move here. |
| E. Live TV | 1.8 | New guide, channels, recordings, schedule | Needs a Live TV test setup first (an IPTV source or tuner behind a test server). Folds in #102. |
| F. Player screen | 1.9 | New player controls and overlays | New Compose UI on the existing PlaybackController/engine (wrap, see 4). |
| G. 2.0 launch | 2.0 | "All-new LumaFin" | Remove the old screens (#94), finish the Back/resume pass (#118), launch (#95). Playback engine is still upstream-derived, so 2.0 stays GPL-2. Wording: "all-new interface, built on Jellyfin's playback core" (as #95 already says). |
| H. Own playback engine | 2.1–2.2 | Same look; new engine behind a switch, then default | Built on media3 directly (the phone app's player is the starting point), with our passthrough, audio-clock and memory fixes re-implemented from their documented behavior. Device matrix must pass before it's the default (see 4). Old engine removed a release later. |
| I. Clean-up and licence decision | 2.3 / 3.0 | Nothing visible | Remove remaining upstream files (integration, socket, Android TV channels, buildSrc), rename the `org.jellyfin.androidtv` packages (keep launcher entry points with activity aliases), provenance audit, licence decision. |

#118, #94 and #95 stay in 2.0 as they are, with #118 started in step C.

## 4. Playback strategy

**Keep, then wrap, then rewrite.**
- **Keep** (now to 1.8): the engine and controller don't change. Bug fixes continue there.
- **Wrap** (1.9): a small LumaFin playback interface (play queue, state, tracks, seek, progress events) on top of
  PlaybackController/VideoManager. The new Compose player screen talks only to that interface.
- **Rewrite** (2.1+): a second implementation of the same interface on media3 directly, chosen in Settings (test builds
  first). The phone app's player and our documented fixes are the starting point. The switch to default happens only
  after the full matrix passes, and the old engine stays one release as a fallback.

Device test matrix before switching (each row: start, resume, seek ±10 s/±5 min, audio/subtitle change, next episode,
Back, 30-minute soak):

| Device | Who | Must cover |
|---|---|---|
| Sony X90J (Android TV 10) | Signed test builds | Dolby/DTS passthrough over ARC, TrueHD→AC3, audio clock after big seeks, HDR10 |
| Nvidia Shield | Testers | DV profile 7/8 fallback, passthrough, 4K HEVC direct play |
| Google TV (Chromecast with Google TV / Streamer) | Testers | DV profile 8, AV1, low memory, launcher channels |
| Fire TV Stick (4K Max / Lite) | Fire TV emulator for memory and navigation; a real Stick for audio and video | Low-memory kills, Dolby passthrough on Fire OS, the late-audio-after-seek case |
| Emulators (LumaFin_TV) | Development | Everything except real audio/video output |
| Content set | Test library and test user | DV (P5/P7/P8), HDR10, HEVC/AV1/H.264, TrueHD/DTS-HD/EAC3/AAC, image subtitles (PGS) and ASS, forced subs, 50+ episode series, Live TV streams |
| Live TV | Needs a working Live TV source | Channel start, channel change, stall recovery, guide → play |

## 5. Licensing

Facts today:
- The fork (and so the TV app) is **GPL-2.0**. The phone app repo also carries a GPL-2.0 licence and the upstream
  build setup.
- The **Jellyfin Kotlin SDK is LGPL-3.0**. A non-GPL app can use it, with its licence notice, as a replaceable library.
- **`org.jellyfin.media3:media3-ffmpeg-decoder` (used by the TV and phone apps) is GPL-3.0.** A GPL-free end state must
  drop it. Options: build our own decoder from media3's ffmpeg extension (Apache-2.0) against an LGPL-only ffmpeg build,
  or rely on the server to convert audio the device can't decode.
- media3, Leanback, Compose and Coil are Apache-2.0. The libass subtitle library's licence still needs checking.

What it takes to end with no GPL-derived code:
1. **Clean-room discipline from step A.** New screens are written from behavior specs, screenshots and our own notes,
   not by translating upstream files. New code lives in new packages. Every new file gets a provenance header, and a
   `PROVENANCE.md` and CI check list the upstream files still present, so the remaining GPL surface shrinks visibly
   each release.
2. **Our own fixes inside upstream files** (passthrough, audio clock, memory) count as derived. They get re-implemented
   from their documented behavior in step H, not copied.
3. **At the end**: a diff/similarity audit against jellyfin-androidtv, removal of upstream build files, and a decision
   on the new licence. Old GPL releases must keep their source available: the current public repo stays up.
4. **Get legal review before relicensing.** Two open questions for a lawyer, not for us: what counts as derived after
   a step-by-step rewrite inside the fork, and the copyright status of AI-written code.

Until step I, every release (including 2.0) is GPL-2.0, its source stays public, and the store text keeps crediting
jellyfin-androidtv.

## 6. Effort, risks and what we stop doing

Rough effort at the current pace :

| Step | Effort |
|---|---|
| A Foundation | 3–4 weeks (core extraction shared with the phone app) |
| B Home and browsing | 3–4 weeks |
| C Details | 3 weeks |
| D Settings, setup, accounts | 3–4 weeks (volume, plus migration testing) |
| E Live TV | 3–4 weeks, after a Live TV test source exists |
| F Player screen | 2–3 weeks |
| G 2.0 launch | 1–2 weeks |
| H Own engine | 6–10 weeks including the device matrix |
| I Clean-up and licence | 2–3 weeks plus legal review |

That's about 6–9 months to 2.0 and 9–14 months to a GPL-free app, with 1.x fixes continuing alongside.

Risks:
- **Losing sign-in or settings on update.** Keep the preference keys and the account store format, and test every
  upgrade path each release.
- **Playback regressions** (Dolby, passthrough, Fire Stick memory): this is why the engine goes last, behind a switch,
  with the matrix.
- **Live TV can't be tested today.** It needs a source before step E.
- **Two code bases in one app during the transition.** Larger APK and more memory on Fire Sticks until old screens go.
  Watch PSS each release (baseline today: 155–169 MB).
- **Core drift between the phone and TV repos.** Fix it by landing core changes in both repos in the same batch.
- **Scope creep.** Keep the rule of one roadmap version at a time; new ideas go to "later".

Stop doing:
- **Regular upstream merges stop at step A.** Afterwards, check upstream releases monthly and cherry-pick only security
  and playback fixes into areas we haven't replaced. That stops completely at step H.
- No new features on old Leanback screens once their replacement is scheduled; only bug fixes there.

## 7. LumaFin-v2 repo

Private, created October 23. Only a README and `docs/design-opportunities.md` (planning, no code). Its README rule
("don't copy source from jellyfin-androidtv or LumaFin v1") matches the clean-room discipline in section 5, but its
from-scratch, separate-repo approach is the one we're not taking.

Recommendation: copy its two documents into this repo under `docs/2.0/` (README as the clean-room rules), then archive
LumaFin-v2 (read-only, still private). Don't reuse it as the code home; a new repo would lose the package continuity
that lets users update.
