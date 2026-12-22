# LumaFin roadmap

The plan for each upcoming version, in order. Every feature has a GitHub issue in its
version's milestone, and the [By version](https://github.com/users/bagodees/projects/1/views/2)
project view shows them together. Design details for the redesign are in
[docs/redesign-plan.md](docs/redesign-plan.md).

## How to use this roadmap

- **Work on the current version only.** Finish or explicitly defer every item in the
  current version before starting items from a later one.
- **Don't start later items early** without the owner's approval, even when they look
  easy or related. If an approved exception happens, note it in the issue.
- **Scope is settled before a version starts.** New ideas go to a later milestone
  (or "1.x later"), not into the version being built.
- **Order within a version** follows the list below unless the owner says otherwise.
- Bug fixes for the released app go in **1.0.x** at any time.
- When a version ships, mark it Complete here and move **Current version** to the next one.

Statuses: **Planned**, **In progress**, **Complete**, **Deferred**.

**Current version: 1.2.2.** Next: 1.3. The remaining 1.0.x items wait only on outside steps (Amazon's review and the Google Play testing period); fixes for the released app still go in 1.0.x.

---

## 1.0.x: launch and fixes

Status: In progress (waiting on Amazon review and Play production access). Milestone: [1.0.x](https://github.com/bagodees/LumaFin-AndroidTV/milestone/1).

The released app on Google Play, Amazon Appstore and GitHub. No redesign work.

### Google Play ([#1](https://github.com/bagodees/LumaFin-AndroidTV/issues/1))

Closed testing is active with 1.0.0 (code 1000101). Google requires 12 testers opted in
for 14 days before production access. Details: [Google Play setup](docs/google-play-setup.md).

1.0.1 (code 1000199) packages the TrueHD surround fallback fix
([#106](https://github.com/bagodees/LumaFin-AndroidTV/issues/106)). Signed builds and
377 app unit tests passed. GitHub v1.0.1 is published; the website release feed is
updated. Play Alpha 1.0.1 was submitted for review on October 24; quick checks
are running and tester availability is not yet confirmed. Sony/Beam surround confirmation
remains pending in #106; Amazon's in-review submission is unchanged.

1.0.2 (code 1000299) shipped under 1.0.x with the Dolby Vision direct-play and
remote search-navigation fixes ([#108](https://github.com/bagodees/LumaFin-AndroidTV/issues/108),
[#109](https://github.com/bagodees/LumaFin-AndroidTV/issues/109)). GitHub is published
and the website download/update links point to 1.0.2. Play Alpha was submitted for
review on October 24; tester availability awaits approval. Amazon's in-review
submission remains unchanged. No new Play/Amazon checklist items are completed.

- [x] Play developer account, Play App Signing with the existing key, and a release bundle
- [x] Store text, screenshots, TV artwork, privacy policy and Data safety
- [x] Hide the GitHub update notice for Play installs
- [x] Reach 12 testers for 14 days
- [ ] Apply for production access and publish. December 22, 2026: application submitted in Play Console (Google says it usually takes 7 days or less); publish once access is granted

### Amazon Appstore ([#79](https://github.com/bagodees/LumaFin-AndroidTV/issues/79))

Initial 1.0.0 listing verified Live on Appstore October 28, 2026. The owner approved
updating Amazon to stable 1.1.2; the Fire TV package is built from the 1.1.2 release
source, with no unreleased 1.2 changes. 1.1.2 (1010299) was submitted October 28,
approved and live on October 29 (Amazon Console checked October 30: Live, no upcoming
version). 1.2.0 was held for the Fire Stick memory fix; 1.2.1 (1020199) submitted October 30, In Review on October 31, Amazon estimates November 4. Submission status and verification:
[Amazon preparation](docs/amazon-appstore.md).

- [x] Developer profile, Fire TV build, artwork and privacy declarations
- [x] Submit for review
- [ ] Confirm the approved listing installs and updates on a physical Fire TV
- [ ] Point the website's Fire TV card to the Appstore listing

### Open bugs

- [x] Subtitles sit behind the player controls while they're open ([#119](https://github.com/bagodees/LumaFin-AndroidTV/issues/119))
- [x] Library status line overlaps the last row of cards ([#120](https://github.com/bagodees/LumaFin-AndroidTV/issues/120)); both fixed on lumafin-main, not yet released
- [x] Crash when a title is sent from a phone (Play or Resume while casting) to a TV that is already playing something; seen on a Fire TV Stick 4K Max on October 28. Two causes: the "keep the same audio language" lookup ran before the new title's tracks were loaded (also in upstream Jellyfin), and the old player then closed the new one. Fixed on lumafin-main, not yet released
- [ ] Video stays frozen after a big skip until Play is pressed, then the sound comes 2-3 seconds late; seen on a Fire TV Stick 4K Max with Dolby passthrough (Spider-Man: No Way Home), not on the phone app. Likely cause: the 1.1.2 audio-clock guard froze when the head kept reading the old position after a seek. The guard now takes a reading that stays far ahead as the new start. Fixed on lumafin-main; waiting for a Fire Stick test of 1.2.0-test.12. October 30: sound about 1 second behind after skips came back on 1.2.1-test.1 and test.3 (same code) and went away after restarting the Stick; Fire OS was also reloading its own pages in the background. Points to the Stick running low, not the build; watch for it after a fresh restart
- [x] Fire TV Stick 4K Max (2 GB) closes LumaFin for low memory during long seeks in a 4K Dolby Vision title, while the official app does not (October 28; reported by the new exit reports, test.12 to test.15). Fixed on lumafin-main so far: 64 MB buffer cap (or a third of the heap) on devices under 3 GB, Home backdrops and cached images freed while a video plays, the libass subtitle handler and replaced players now released, and no empty scrub-preview squares. October 30: test.24 was still closed three times (app memory up to 570 MB while scrubbing 20 minutes). Cause: every scrub preview decoded its whole sheet of previews (about 23 MB). Each sheet is now decoded once and reused; scrubbing a 4K title on the 2 GB emulator peaked at 241 MB (was 341 MB). Confirmed on the Fire Stick with 1.2.1-test.1 and test.3 (no closes, real previews). Released in 1.2.1 on October 30
- [x] Crash server for test builds (approved by the owner October 29 to help with the Fire Stick crashes): GitHub test builds also send crashes and system kills to LumaFin's own GlitchTip at crash.getlumafin.com, with server addresses, IP addresses and tokens removed and devices told apart only by a random id. Store builds send nothing there. A crash is no longer also reported as a kill by a signal. November 2: the crash server had still kept a shortened sender IP address on each report, added by the server itself; the web front end no longer passes app users' addresses to it, and the stored ones were wiped. The phone and Apple test builds report there too, and new crashes are passed to the matching Claude chat within 5 minutes
- [x] Episodes took about 6 seconds to start on the owner's Sony X90J (October 29, test.18). Playing an episode first loaded up to 150 following episodes with full media details (about 2.8 seconds for Malcolm in the Middle); now 25 are queued, and on the Sony with test.19 the player opens in 0.5 seconds instead of 2.9. Fixed on lumafin-main, not yet released
- [x] On the Sony the video and audio decoders restarted about 0.1 seconds after the first frame, adding about 1.6 seconds (test.18 and test.19, not on the emulator). The HDMI audio output (soundbar on ARC) starting up counts as a capability change, and the player then chose its tracks again; upstream added that re-check to keep passthrough on an Nvidia Shield. Now a change is only acted on when it changes how the playing audio format is supported. On the Sony with test.20 an episode plays 1.7 seconds after Resume, down from 6 seconds. Fixed on lumafin-main, not yet released
- [x] The chosen audio track was not played when a file marks another one as default: Spider-Man: No Way Home showed "English · 5.1" (Dolby Digital) but played TrueHD Atmos, decoded to PCM instead of passing Dolby to the soundbar (October 29, test.20 on the Sony). The track is now part of the player's first track choice, and the check once playback is ready asks the player which track is really playing. Switching to it just after the start had kept a Dolby Digital start waiting about a second after the picture was ready. On the Sony with test.21 the audio goes out as Dolby Digital passthrough over HDMI ARC and stays on it through big skips. Fixed on lumafin-main, not yet released
- [x] Closed details pages, player overlays and old copies of Home stayed in memory (up to about 7.8 MB each time; found with LeakCanary on the emulator, October 29). Their focus listeners were removed after the page had left the window, which missed the window's observer. They now come off as the page leaves. Your place on Home after details or playback is unchanged. Fixed on lumafin-main, not yet released
- [x] A title's automatic subtitle or audio choice carried over to the next, unrelated title: after Spider-Man: Homecoming started with its default forced subtitles, The Two Towers turned on full English subtitles, which the server had to burn in, so the stream restarted (about 3 extra seconds; October 29, test.22 on the Sony). Only the viewer's own changes in the player now carry over to later titles. Fixed on lumafin-main, not yet released
- [x] Crash when the server sends a message the Jellyfin SDK can't read, such as a plugin's install notice without an overview (seen when SeerrFin was installed). The SDK reads these in its own background task, so the app can't catch the error there; unreadable messages are now left out before the SDK reads them. Fixed on lumafin-main, not yet released
- [x] Back on a movie's details page closed the app after watching it (seen on the Sony with The Two Towers). When the screen was rebuilt during the movie, such as the TV switching to HDR, the player closed and went back twice: the details page stayed on screen but the app thought nothing was behind it. The player now goes back once, and an HDR switch no longer rebuilds the screen. Fixed on lumafin-main, not yet released
- [x] My Requests can show an "Unknown" card with no artwork when SeerrFin sends a request without its title or images (seen in the Apple app on the owner's server, October 31). Those requests now take the title, year and artwork from Seerr's details for the title; in the shared core, so the phone app gets it too. Fixed on lumafin-main for 1.2.2, not yet checked on a device

### Open bugs found October 31

- [x] Crash on the friend's Fire Stick when coming back to Home right after a movie (1.2.1-test.3, October 31, after Thunderbolts*). Home waits to load its rows until it's on screen, and the "reload after watching" check ran over a row that hadn't loaded yet. Rows that haven't loaded are now skipped (they load fresh anyway). Fixed on lumafin-main for 1.2.2, not yet on a device
- [x] Some movies stall on the friend's Fire Stick 4K Max in LumaFin but play in the official app (Thunderbolts*, Spider-Man: Homecoming; October 31). Both apps get the same server conversion for Thunderbolts* (4K Dolby Vision tone-mapped to SDR HEVC at about 26 Mbps); LumaFin reached 0:50 in 11 minutes, the official app played 1h42m. Cause: LumaFin's 64 MB buffer cap on devices under 3 GB (added October 28) holds only about 19 seconds of a stream that size, while the official app keeps about 144 MB. On the Fire Stick emulator a 30-second slowdown to 5 Mbps stalled playback after 19.5 seconds with 64 MB and caused no stall with the cap raised to 128 MB (about 38 seconds; app memory 287 MB, was 234 MB). Fixed in 1.2.2-test.2, published as a GitHub pre-release on November 1 for the friend's Stick. Emulator stress test with 128 MB: 6 long seeks peaked at 302 MB, scrubbing with previews at 335 MB (the Stick closed LumaFin at about 360 MB on October 28); if the Stick is closed for low memory again, try 96 MB. The AC-3 audio path on converted streams was not tested (the emulator gets AAC)

### 1.2.2 additions

- [x] Search also shows titles from Seerr that aren't in the library, in a "Not in your library" row after the library results; selecting one opens its Seerr page with Request ([#100](https://github.com/bagodees/LumaFin-AndroidTV/issues/100)). Only when SeerrFin is on the server and Seerr rows are turned on; titles already in the library are left out. The phone app already did this. Added October 31 with the owner's approval. Checked on the TV emulator; done on lumafin-main, not yet released

### Physical TV checks ([#78](https://github.com/bagodees/LumaFin-AndroidTV/issues/78))

- [x] Confirm the October fixes on a real TV ([checklist](docs/v1-remaining-checks.md)); completed by the owner on the Sony X90J, October 2026

---

## 1.1: the LumaFin layout

Status: Complete. GitHub release [1.1.0](https://github.com/bagodees/LumaFin-AndroidTV/releases/tag/v1.1.0) published October 26, 2026 with owner approval. Website download/update feed updated and verified live with separate owner approval. Google Play Alpha 1.1.0 submitted and verified in review (submission 9, October 26). Production access remains locked during closed testing. Amazon remains untouched. Milestone: [1.1](https://github.com/bagodees/LumaFin-AndroidTV/milestone/2).

Release notes: [1.1.0](docs/releases/1.1.0.md).

1.1.1 (code 1010199) is a bug-fix release: Home keeps your place when going back
from a show or movie instead of reloading. Rows still update after playback and
watched-status changes. GitHub and the website/update feed are live. Google Play
Alpha is submitted and verified in review (submission 10, October 26).
Amazon remains untouched. Release notes: [1.1.1](docs/releases/1.1.1.md).

1.1.2 (code 1010299) fixes Dolby passthrough audio falling behind the picture on
Sony Bravia TVs, player-controls relayout overhead, and a background crash after
sign-out. On the owner's Sony X90J, 1.1.2-test.3 (1010203), installed October 27,
caught a backwards audio-position step and kept audio in sync at 6:27 AM; player
controls are also confirmed on the TV. Release approved October 27; signed builds
and 383 unit tests passed. GitHub v1.1.2 and website/feed are verified live; Play
Alpha 1.1.2 is submitted at full rollout and verified In review (submission 11,
October 27, 7:54 AM); tester availability awaits approval. Amazon remains untouched.
Release notes: [1.1.2](docs/releases/1.1.2.md).

1. [x] Design two Home concepts and choose one ([#80](https://github.com/bagodees/LumaFin-AndroidTV/issues/80)): concept A (side rail with a preview area) chosen; concept B (top bar with backdrop) becomes a Home style option in 1.2
2. [x] New Home screen, concept A ([#81](https://github.com/bagodees/LumaFin-AndroidTV/issues/81))
3. [x] LumaFin layout by default, with "Switch to classic Jellyfin style" ([#82](https://github.com/bagodees/LumaFin-AndroidTV/issues/82))
4. [x] Side menu on Search, Libraries, library grids and the Live TV guide; grids scroll top to bottom with an A–Z strip ([#111](https://github.com/bagodees/LumaFin-AndroidTV/issues/111))
5. [x] New details pages for movies, series, seasons and episodes, with the side menu ([#85](https://github.com/bagodees/LumaFin-AndroidTV/issues/85))
6. [x] Side menu entry for each library, Live TV straight to the guide, Libraries only as overflow ([#112](https://github.com/bagodees/LumaFin-AndroidTV/issues/112)); added October 26 with the owner's approval
7. [x] Tabbed library pages for Movies and TV: Recommended, Library, Collections/Studios and Genres ([#92](https://github.com/bagodees/LumaFin-AndroidTV/issues/92)); moved from 1.x later on October 26 with the owner's approval

---

## 1.2: settings, menus and Home options

Status: Released October 30, 2026 as 1.2.0 (1020099) on GitHub and the website, Google Play closed testing (Alpha) and Amazon (submitted for review). Milestone: [1.2](https://github.com/bagodees/LumaFin-AndroidTV/milestone/3). Release notes: [1.2.0](docs/releases/1.2.0.md).

Also done since 1.1.2 and shipping with 1.2: the show's cast on episode pages, whole posters in wide cards, a Top Rated row that favours well-reviewed titles, and fixes from the October 27 TV pass (Back to Home in Settings, the episode button row, season episode cards, matching Continue Watching artwork in the TV library).

The owner decided on October 27 to skip a 1.1.3 release unless something urgent comes up. Fixes made since 1.1.2 ship with 1.2: subtitles above the player controls (#119), the library status line fade (#120), the side menu server name contrast, the inset profile picture, and Home no longer jumping back to the top while you browse (finishes the 1.1.1 "keep your place on Home" fix, which only covered coming back from details).

1. [x] Home style option: top bar with backdrop, concept B ([#110](https://github.com/bagodees/LumaFin-AndroidTV/issues/110))
2. [x] Reorganize settings into a full-screen layout ([#83](https://github.com/bagodees/LumaFin-AndroidTV/issues/83))
3. [x] One LumaFin action menu for every card ([#84](https://github.com/bagodees/LumaFin-AndroidTV/issues/84))
4. [x] Pin genres, studios, playlists and Favorites to Home ([#96](https://github.com/bagodees/LumaFin-AndroidTV/issues/96))
5. [x] Remove a show from Next Up ([#97](https://github.com/bagodees/LumaFin-AndroidTV/issues/97))
6. [x] Video/photo filter for mixed libraries ([#86](https://github.com/bagodees/LumaFin-AndroidTV/issues/86))
7. [x] Use the Home Screen Sections plugin when the server has it, with LumaFin's own sections otherwise ([#107](https://github.com/bagodees/LumaFin-AndroidTV/issues/107))
8. [x] Choose which libraries appear in the side menu ([#113](https://github.com/bagodees/LumaFin-AndroidTV/issues/113))
9. [x] Request movies and shows through Seerr ([#100](https://github.com/bagodees/LumaFin-AndroidTV/issues/100)); moved from 1.x later on October 27 with the owner's approval. Uses the SeerrFin server plugin: Trending/Upcoming rows, a My Requests row with each request's status, a details page for titles not in the library (laid out like the movie pages, with Request, a season picker, Trailer, Cast and More Like This; added October 28 with the owner's approval), and requesting missing seasons from a show's page. Issue left open for the owner to close
10. [x] Card style settings: Landscape or Portrait for Continue Watching, other Home rows and library grids ([#123](https://github.com/bagodees/LumaFin-AndroidTV/issues/123)); added October 27 with the owner's approval
11. [x] One look across screens: Seerr, genre, details, actor and library grid cards match Home's cards and spacing; row titles in title case; card lines show year and rating; the clock in one spot; the side menu dims the page; fixes for watched checks on titles being rewatched, the Seerr request popup opening on Request, Search keeping the last backdrop and "0:00" on shows without episodes. Added October 27 with the owner's approval
12. [x] Settings polish, moved from 1.x later on October 28 with the owner's approval: a description under the highlighted settings category ([#124](https://github.com/bagodees/LumaFin-AndroidTV/issues/124)), Appearance split into Style, Cards, Spoilers and Accessibility ([#125](https://github.com/bagodees/LumaFin-AndroidTV/issues/125)), the current value on every choice row ([#126](https://github.com/bagodees/LumaFin-AndroidTV/issues/126)), and version and update status in About ([#127](https://github.com/bagodees/LumaFin-AndroidTV/issues/127)). Also: Back in settings returns to the row you opened, dialog buttons keep Left and Right on the button row, and a Seerr show requested for only some seasons offers the rest

---

## 1.3: setup and personal touches

Status: In progress on the `lumafin-1.3` branch. Milestone: [1.3](https://github.com/bagodees/LumaFin-AndroidTV/milestone/4).

Started November 2 with the owner's approval while 1.2.2 waits only on device tests. `lumafin-main` stays the 1.2.2 release line (fixes and test builds go there); 1.3 merges in after 1.2.2 ships.

1. [x] Guided first-run setup ([#88](https://github.com/bagodees/LumaFin-AndroidTV/issues/88)): four steps on a fresh install (find your server, who's watching, sign in with Quick Connect first, make it yours with Home style previews from the user's own artwork) and a 3-card Home tour. Every setup screen is rebuilt in the LumaFin style, with connection errors explained on screen. Servers with one visible user or none go straight to Quick Connect. Existing users see nothing new. Walked through by the owner on the emulator November 2; done on lumafin-1.3, not yet released
2. [x] "Fits tonight": pick how much time you have ([#87](https://github.com/bagodees/LumaFin-AndroidTV/issues/87)): a menu item that shows what fits in 30 minutes to 3 hours, or until a chosen time, in groups of 4 cards; "2 episodes fit" plays both back to back from the start, and a long press opens details. An optional "Fits in an hour" Home row, off by default. Played on the emulator November 2 (no resume point or watched mark left); done on lumafin-1.3, not yet released
3. [x] Accent color themes ([#90](https://github.com/bagodees/LumaFin-AndroidTV/issues/90)): an "Accent color" setting with five choices (LumaFin cyan, Violet, Mint, Amber, Rose) that changes focus, buttons and progress, and tints the backgrounds, side menu, panels and artwork to match. Earlier theme choices carry over. Checked in all five colors on the emulator November 3; done on lumafin-1.3, not yet released
4. [x] PIN lock for switching users ([#98](https://github.com/bagodees/LumaFin-AndroidTV/issues/98)): an optional 4-digit PIN per user, kept only on the TV and never backed up. Asked when switching to that user, when the app opens straight into their account, and to open Accounts & Servers settings; 5 wrong tries lock it for 30 seconds; Forgot PIN? uses the server password or Quick Connect. Checked on the emulator November 7 with the test account; done on lumafin-1.3, not yet released
5. [x] Optional theme music on details pages ([#99](https://github.com/bagodees/LumaFin-AndroidTV/issues/99)): Settings > Playback > Theme music, off by default, with Quiet, Medium and Loud. Plays once, carries on between a show's pages, and fades out on playback, leaving or going to the background; nothing is reported to the server. Checked on the emulator November 7; done on lumafin-1.3, not yet released
6. [x] Choose which tab library pages open on ([#114](https://github.com/bagodees/LumaFin-AndroidTV/issues/114)): Settings > Libraries > Libraries open on: Recommended (default), Library or Last used. Checked on the emulator November 7; done on lumafin-1.3, not yet released

Also on lumafin-1.3: the accent colors in setup's "Make it yours" step, and a fix there so Finish no longer gets squeezed off the end of the button row.

---

## 1.x later: not yet assigned to a version

Status: Planned. Milestone: [1.x later](https://github.com/bagodees/LumaFin-AndroidTV/milestone/5).

These move into a numbered version when it's planned. Unordered.

- [ ] Crash server for store builds: an opt-in setting, with the privacy policy and the Play and Amazon data-safety answers updated first (test builds already report there, October 29)

- [ ] Light theme, once every main screen supports themes ([#93](https://github.com/bagodees/LumaFin-AndroidTV/issues/93))
- [ ] Install updates from inside the app on Fire TV ([#101](https://github.com/bagodees/LumaFin-AndroidTV/issues/101))
- [ ] Evaluate wider playback format support ([#103](https://github.com/bagodees/LumaFin-AndroidTV/issues/103))
- [ ] Performance check on low-end Fire TV sticks ([#117](https://github.com/bagodees/LumaFin-AndroidTV/issues/117))

Note for later (October 27): ideas from server plugins whose features other TV players don't offer. No issues yet; the owner will come back to these.

- Featured banner at the top of Home (like the Media Bar plugin)
- Upcoming releases calendar (like Jellyfin Enhanced's Sonarr/Radarr calendar)
- Most Watched row and watch stats (Playback Reporting plugin)
- "Pick something for me" random button
- Player bookmarks and household reviews (Jellyfin Enhanced)

---

## The road to 2.0: a fully custom LumaFin

Approved December 22, 2026. LumaFin is rebuilt screen by screen instead of starting over: every screen moves to
Compose for TV on the `core/` and `design/` modules shared with the phone app, and each version below ships on its
own. The app keeps its package name and signing key, so people simply update and stay signed in. Playback stays on
the proven engine until LumaFin's own engine passes the same device tests. Full plan, inventory and licensing notes:
[docs/2.0/](docs/2.0/) (new screens are written from behavior, not translated from upstream files).

Each version from 1.4 to 1.9 pairs one rebuild step with a few features people have asked for. Each version has its own
milestone, with an issue for its rebuild step and for each feature.

- Regular upstream merges stop with 1.4; after that only security and playback fixes are picked up, until 2.1.
- The phone app's team joins the shared `core/` design after 1.3 ships.
- Every release until the last upstream code is gone stays GPL-2.0 with its source public.

### 1.4: foundation

Status: Planned. Milestone: [1.4](https://github.com/bagodees/LumaFin-AndroidTV/milestone/7).

Rebuild ([#128](https://github.com/bagodees/LumaFin-AndroidTV/issues/128)): shared data layer in `core/` (sign-in and sessions, library data with one cache, playback information,
settings that keep today's keys), a Compose navigation host, TV components in `design/`, and tracking of which files
are still upstream. Nothing changes on screen except a faster start.

1. [ ] Subtitle language priority with fallback ([#116](https://github.com/bagodees/LumaFin-AndroidTV/issues/116))
2. [ ] Remember audio and subtitle choices per series ([#134](https://github.com/bagodees/LumaFin-AndroidTV/issues/134))
3. [ ] Follow the server's Next Up settings, including the date cutoff ([#122](https://github.com/bagodees/LumaFin-AndroidTV/issues/122))

### 1.5: Home, libraries and search

Status: Planned. Milestone: [1.5](https://github.com/bagodees/LumaFin-AndroidTV/milestone/8).

Rebuild ([#129](https://github.com/bagodees/LumaFin-AndroidTV/issues/129)): Home, library pages, search and Fits tonight on the new screens. The old Home stays available behind a
setting for one release.

1. [ ] Option to play straight from Continue Watching and Next Up ([#135](https://github.com/bagodees/LumaFin-AndroidTV/issues/135))
2. [ ] Choose the order of libraries ([#136](https://github.com/bagodees/LumaFin-AndroidTV/issues/136))
3. [ ] Option to hide player controls when pausing ([#121](https://github.com/bagodees/LumaFin-AndroidTV/issues/121))

### 1.6: details

Status: Planned. Milestone: [1.6](https://github.com/bagodees/LumaFin-AndroidTV/milestone/9).

Rebuild ([#130](https://github.com/bagodees/LumaFin-AndroidTV/issues/130)): movie, series, season, episode, person, collection and Seerr pages, with track pickers and theme music.
The Back and resume pass ([#118](https://github.com/bagodees/LumaFin-AndroidTV/issues/118)) starts here.

1. [ ] Series and season redesign ([#91](https://github.com/bagodees/LumaFin-AndroidTV/issues/91))
2. [ ] Multi-part movies: additional parts shown and queued ([#137](https://github.com/bagodees/LumaFin-AndroidTV/issues/137))
3. [ ] The movie's collection as a row on its details page ([#138](https://github.com/bagodees/LumaFin-AndroidTV/issues/138))
4. [ ] Trailer picker when a title has several trailers ([#139](https://github.com/bagodees/LumaFin-AndroidTV/issues/139))

### 1.7: settings, setup and accounts

Status: Planned. Milestone: [1.7](https://github.com/bagodees/LumaFin-AndroidTV/milestone/10).

Rebuild ([#131](https://github.com/bagodees/LumaFin-AndroidTV/issues/131)): settings, setup, sign-in, Who's watching? and PIN on the new screens, keeping every setting and sign-in
through the update.

1. [ ] Playback info overlay: codec, bitrate and play method ([#140](https://github.com/bagodees/LumaFin-AndroidTV/issues/140))
2. [ ] Change maximum quality and bitrate during playback ([#141](https://github.com/bagodees/LumaFin-AndroidTV/issues/141))
3. [ ] HDR and Dolby Vision overrides, including an opt-in "Prefer Dolby Vision over HDR10+" (the default Fire TV
   safety rule stays as it is) ([#142](https://github.com/bagodees/LumaFin-AndroidTV/issues/142))

### 1.8: Live TV

Status: Planned. Milestone: [1.8](https://github.com/bagodees/LumaFin-AndroidTV/milestone/11).

Rebuild ([#132](https://github.com/bagodees/LumaFin-AndroidTV/issues/132)): guide, channels, recordings and schedule. Needs a working Live TV source for testing first.

1. [ ] Live TV stall recovery with Retry ([#102](https://github.com/bagodees/LumaFin-AndroidTV/issues/102))
2. [ ] Record from the player ([#143](https://github.com/bagodees/LumaFin-AndroidTV/issues/143))
3. [ ] Series recording options: all, not yet recorded, or new only ([#144](https://github.com/bagodees/LumaFin-AndroidTV/issues/144))
4. [ ] Episode titles in the guide ([#145](https://github.com/bagodees/LumaFin-AndroidTV/issues/145))

### 1.9: player screen

Status: Planned. Milestone: [1.9](https://github.com/bagodees/LumaFin-AndroidTV/milestone/12).

Rebuild ([#133](https://github.com/bagodees/LumaFin-AndroidTV/issues/133)): new player controls and overlays on top of the existing playback engine.

1. [ ] Show two subtitle tracks at once ([#115](https://github.com/bagodees/LumaFin-AndroidTV/issues/115))
2. [ ] Subtitle size and position from inside the player ([#146](https://github.com/bagodees/LumaFin-AndroidTV/issues/146))
3. [ ] Audio-only conversion for formats the device can't play, such as DTS ([#147](https://github.com/bagodees/LumaFin-AndroidTV/issues/147))
4. [ ] Skip pre-rolls ([#148](https://github.com/bagodees/LumaFin-AndroidTV/issues/148))
5. [ ] Fire TV voice commands through the media session ([#150](https://github.com/bagodees/LumaFin-AndroidTV/issues/150))

## 2.0: the all-new LumaFin

Status: Planned. Milestone: [2.0](https://github.com/bagodees/LumaFin-AndroidTV/milestone/6).

Every screen is new; playback still runs on the proven engine built on jellyfin-androidtv, and the launch says so.

1. [ ] Back and resume consistency pass ([#118](https://github.com/bagodees/LumaFin-AndroidTV/issues/118))
2. [ ] Remove the old Home and details screens ([#94](https://github.com/bagodees/LumaFin-AndroidTV/issues/94))
3. [ ] Launch 2.0: store listings, website, README and release notes ([#95](https://github.com/bagodees/LumaFin-AndroidTV/issues/95))

### 2.1 and 2.2: LumaFin's own playback engine

Status: Planned.

A new engine built directly on media3 runs behind a setting (test builds first) and becomes the default only after
the full device test pass: Sony, Shield, Google TV, Fire TV, Dolby Vision, passthrough and Live TV. The old engine
stays one more release as a fallback. Formats the device can't decode go to the server for audio conversion; an own
decoder build is considered only if quality or start time suffers.

### 2.3 or 3.0: the last upstream code

Status: Planned.

The remaining upstream files go (Android TV home channels, remote control, build setup), packages are renamed with
launcher entry points kept, and the code is checked for anything still derived from upstream. Legal review before any
licence change.

### After 2.0

Not yet assigned to a version. Milestone: [After 2.0](https://github.com/bagodees/LumaFin-AndroidTV/milestone/13).

- [ ] Kids mode using the server's access schedules ([#105](https://github.com/bagodees/LumaFin-AndroidTV/issues/105))
- [ ] SyncPlay group watching ([#104](https://github.com/bagodees/LumaFin-AndroidTV/issues/104))
- [ ] Dolby Vision profile 7 to 8.1 conversion (experimental; needs real hardware) ([#149](https://github.com/bagodees/LumaFin-AndroidTV/issues/149))

---

## Phone, foldable and tablet app

Moved to its own repository on October 28, 2026: [LumaFin-Android](https://github.com/bagodees/LumaFin-Android),
with its own roadmap. It shares the TV app's ID and store listing; `core/` and `design/` are kept in step in both repositories.

---

## Not planned

- An independent rebuild in a separate codebase (withdrawn October 23, 2026).
- Playlist management; the music-focused review ([#60](https://github.com/bagodees/LumaFin-AndroidTV/issues/60)) is closed.

Contributor changes require maintainer review; automatic merging is disabled.
