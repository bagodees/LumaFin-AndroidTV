# V2 design opportunities

Copied from the private LumaFin-v2 planning repository on December 22, 2026, for the 2.0 plan. Names of other apps and products in the original are replaced with neutral labels ("TV client A", "TV client B", "media platform C", "media platform D"); links to them are removed.

Research notes, October 22, 2026. These are proposals to validate, not accepted implementation scope, a release promise, or claims that other clients lack the features. Keep the foundation milestone focused on original design and reliable core playback.

## Evidence and positioning

Initial hands-on inspection: two other Jellyfin TV clients (A and B), Android TV emulator, the same signed-in Jellyfin server. TV client A offers audio/subtitle selection before playback in More. TV client B offers it beside Play. LumaFin exposes labeled selectors in its details column. This is a presentation/discoverability difference, not an exclusive feature. Competitor settings and layouts were not exhaustively tested; no performance benchmark was performed.

Media platform C's collection/watchlist workflows suggest useful ways to organize and choose media. Media platform D's Home section configuration supports source restrictions, artwork choices and dynamic views; its cinema features illustrate a deliberate start-of-viewing experience. Borrow the problems and interaction principles, not source code, assets, brand styling, or a matching screen layout.

Proposed positioning to test: a Jellyfin TV client that helps you decide what to watch, understand what will play, and return to exactly where you were.

## Priority candidates for prototypes

### 1. Choose something that fits tonight

Problem: browsing an entire library is work when someone has 25 or 90 minutes.

Flow: choose available time, movie/episode, unwatched/rewatch, and optional genre. Show a small shortlist from permitted library content with plain reasons: "23 minutes, unwatched, next episode". Let users exclude an option and save a filter as a Home row. Default to deterministic metadata filtering, not an external AI recommendation service.

Potential distinction: a complete remote-friendly decision flow instead of another generic recommendation row. Not claimed unique.

Feasibility: medium. Depends on runtime/genre quality, episode ordering, pagination and available server queries. Missing duration must be shown as unknown rather than silently treated as fitting. Measure time and remote presses to reach a satisfactory title.

### 2. A clear before-Play summary

Problem: labels such as DTS-HD, forced subtitles, HDR and alternate versions are difficult to interpret, and surprises appear after playback begins.

Flow: display version, selected audio, subtitles and resume/start choice together. Explain remembered choices: "English audio remembered for this series". If unavailable, show the fallback and offer a correction. A compact compatibility summary could distinguish server metadata from the actual negotiated playback plan.

Potential distinction: transparent choices and understandable fallback behavior, not merely the existence of track menus. LumaFin v1 already remembers scoped choices; reimplement this independently rather than importing fork code.

Feasibility: medium for the summary; high for dependable capability guidance. Never promise Direct Play, HDR output, surround passthrough or no transcoding from a filename or codec alone. Query playback information where appropriate, label provisional information, and confirm actual behavior after startup.

### 3. Predictable navigation and exact return

Problem: losing the selected card, row or settings position makes remote browsing frustrating.

Flow: Back restores the previous item and scroll position after details, search or playback. Define consistent Up/Down boundaries, a visible route to Home, readable labels for focused controls, and one clearly named quick-actions menu. No essential action may require an undisclosed long press. Preserve logical position across refreshes and text-size changes when the item still exists.

Potential distinction: a measurable reliability and usability standard, rather than a market-exclusive feature.

Feasibility: medium/high across lifecycle and asynchronous data changes. Prototype and test a navigation map, including removed items, short rows and server errors. Acceptance: repeatable return to the same logical item without hidden focus or loops, on physical TVs.

## Secondary candidates

| Candidate | User benefit and proposed flow | Cost / constraints |
| --- | --- | --- |
| Home editor with live preview | Create named views such as Weeknight, Movie Night or Rewatch; adjust rows/artwork/density on the TV with a preview and Undo. Start from templates rather than a long settings list. | Medium. Customizable rows already exist elsewhere. Begin on-device; cross-device sync requires a separate design. |
| Session planning | Queue two episodes and show estimated finish time; optionally stop after the current episode or a chosen count. Preview autoplay behavior before starting. | Medium. Account for credits, runtime gaps and resumed titles. Existing sleep timers/queues mean differentiation must come from the combined workflow. |
| Spoiler-safe browsing | Hide unwatched episode summaries, thumbnails and revealing titles across Home, details and search, with an explicit reveal action. | Medium. Audit every surface; do not promise universal spoiler protection from one blurred image. User progress may change externally. |
| Understand and recover from playback trouble | Plain explanations for server unavailable, missing file, subtitle fallback and transcoding failures; offer only meaningful actions and a private copyable diagnostic report. | High. Requires structured errors and redacted logs. No guaranteed auto-fix or automatic transmission. |
| Accessible TV presentation | A readable layout preset, strong focus, adjustable text and visible labels, with a live preview and consistent navigation after recreation. | Medium. Broad accessibility audit and physical testing needed. Never claim certification from visual inspection. |
| Named editions and version comparison | Compare theatrical/extended cuts, resolution and track availability before choosing; keep resume semantics clear. | Medium/high. Depends on Jellyfin metadata/grouping and permissions; do not imply other platforms' edition APIs exist in Jellyfin. |
| Explainable library discovery | Rows say why a title appears and allow a visible filter adjustment; save a useful combination as a local view. | Medium. Media platforms C and D already have rich collection/filter systems. Avoid implying ratings or recommendations are uniquely ours. |

## Inspiration to use selectively

- Media platform C collections: grouping can make a library easier to browse. Turn this into a clear purpose-led viewing flow, not a clone of its sidebar.
- Media platform C watchlist/discovery: reduce the distance between hearing about a title and watching it. Start with the user's existing library; external catalog discovery, requests and social systems are later scope decisions.
- Media platform D dynamic Home sections: configurable source/filter/presentation combinations are valuable. Explore an easier TV-native editor with a preview rather than claiming more switches is differentiation.
- Media platform D Cinema Intros: deliberate session setup can feel polished. Optional local trailers/intros are lower priority than immediate reliable playback, require suitable content/server support, and must never block Play or surprise users.

## Do not prioritize merely to compete

A bigger hero carousel, more themes, badges, animation, Seerr integration, generic watchlists, MPV support and cinema intros are not evidence of uniqueness. Do not build social accounts, tracking, a hosted recommendation backend, multi-platform clients or a universal streaming catalog just to make a feature list longer. Avoid claims of being faster, lighter or more stable without repeatable same-device measurements.

## Validation before committing to a direction

1. Ask current testers what slows down choosing, starting and resuming a title. Record actual examples rather than asking whether a feature sounds nice.
2. Prototype the three priority flows with original assets/sample data. Review at TV viewing distance with D-pad navigation.
3. Run the same tasks in current LumaFin, TV client A and TV client B, noting versions and settings. Compare task completion, wrong turns and required remote presses.
4. Select one coherent product direction. Add implementation issues only after scope review; keep a basic reliable player as the foundation.

## References reviewed

Public feature documentation for the clients and platforms above (links kept in the private planning notes).

Media platforms C and D information above is documentation research, not hands-on testing of their current TV apps. Competitor capabilities can change; recheck before making public comparisons.

## Installed-app design patterns and an original LumaFin direction

Additional design synthesis, October 22, 2026. Based on the hands-on observations above, not a new exhaustive inspection. An observed pattern is evidence of an interaction, not proof that it is optimal or exclusive.

| Observed pattern | What is useful | Original LumaFin interpretation to prototype |
| --- | --- | --- |
| TV client A: expanded left navigation | Destinations are readable and easy to scan. | A compact navigation rail that expands with labels on focus, with stable return behavior. Compare against a labeled top bar before choosing; do not offer multiple navigation systems initially. |
| TV client A: artwork and metadata follow the focused title | A person can evaluate a title without opening every details page. | A stable preview area with a short description, remaining runtime and a clear Resume/Open action. Delay artwork transitions slightly during rapid navigation and support reduced motion. Avoid moving card geometry or autoplaying previews by default. |
| TV client A: season tabs and an episode thumbnail strip | Series context and nearby episodes remain visible together. | A series workspace combining season selection, episode progress and the next unwatched episode. Keep selected season and episode distinct and restore both on Back. |
| TV client A: consolidated More menu | Secondary actions need not crowd the main action row. | One clearly labeled Actions menu with consistent ordering. Keep Play, Resume, Audio and Subtitles directly discoverable; reveal advanced options progressively. |
| TV client B: prominent artwork with detail sections | Artwork establishes identity while sections organize substantial information. | An original details layout with a readable information panel over a restrained backdrop, followed by clear Episodes, People and Related sections. Maintain full-screen scrims and contrast in loading, empty and keyboard states. |
| TV client B: audio/subtitle controls beside Play | Playback preparation is spatially connected to starting playback. | A labeled playback setup panel beside the primary action: audio, subtitles, version and remembered preferences. Always show the selected values rather than relying on icon recognition. |
| TV client B: cast, crew, studios, chapters and related sections | Details can lead to purposeful exploration. | A contextual Explore section with plain labels and a reliable return trail. Start with supported Jellyfin metadata; do not add empty tabs to match a checklist. |
| TV client B: focused player controls expose many actions | Advanced playback tools can remain available. | A minimal primary transport row, with an explicitly labeled secondary tools panel. Show a text label for every focused control; keep the timeline and bottom labels within safe bounds. |

### A recognizable visual and interaction identity

Proposed direction: a calm, purpose-led viewing workspace. This is an original design brief, not a claim that individual ingredients are new.

- **Three clear jobs:** Continue, Find something, and Browse your library. Prototype these as Home entry points within one consistent navigation structure, not three disconnected apps.
- **One information hierarchy:** title and watch state first; available time and meaningful playback choices second; technical metadata on demand. Avoid making every badge equally prominent.
- **A signature playback setup panel:** readable selected values, understandable preference scope and a clear start/resume choice. This should feel like a central part of LumaFin rather than a settings dialog attached to a poster grid.
- **A persistent viewing session:** a small, explicit Tonight queue with finish time and stop rules, reachable from browsing and playback. Queue state must remain clear if items disappear or metadata is incomplete. Start local; do not imply automatic multi-device session sync.
- **Artwork with restraint:** consistent typography, spacing, card shapes, focus treatment and gradients across Home, search, details, dialogs and player. Art supplies atmosphere; text remains readable even with missing or unusually bright artwork.
- **Motion communicates navigation:** restrained transitions explain where the user went and returned. No compulsory animation, gratuitous zooming, or moving focus targets; respect reduced motion.
- **Honest state design:** visible loading, empty, offline and retry states. A decorative backdrop must never be the only sign that the app is still working. Focus remains available during recoverable failures.
- **Personalization through useful presets:** begin with a polished default plus a few previews for density, text and Home composition. A deep theme editor is a later decision, not the identity itself.

### Baseline quality versus potential reasons to choose LumaFin

Baseline expectations: pre-play track selection, legible metadata, favorites, series browsing, reliable playback, visible focus, settings persistence and predictable Back behavior. These require excellent execution but are not sufficient marketing differentiation.

Potential product signatures to validate together:

1. **Find something that fits tonight:** a short, explainable selection flow based on available time and library content.
2. **Know what will play:** one understandable preparation panel, including remembered choices and honest fallback explanations.
3. **Control the whole session:** queue, finish estimate and stop rules visible before starting and easy to revise while watching.

Exact return navigation and resilient state handling underpin all three. The ambition is for this combined experience to be recognizably LumaFin, even without its logo. Do not claim market leadership or competitor deficiencies until evidence supports those claims.

### Next design experiment

Create two original low-fidelity Home concepts and one details/player flow using neutral sample content. Compare the concepts on a TV with a remote before polishing visual assets. Test: resume an episode, find something under 30 minutes, change subtitles before Play, plan two episodes, return to the same card, and recover from an unavailable server. Record task completion, wrong turns, remote presses and readability at normal viewing distance. Evaluate cold launch, large text, missing artwork and keyboard-open states as first-class designs.

Do not reproduce a competitor's screen arrangement, assets or source. Retain the independent implementation requirement for v2. These notes extend research; they do not expand the approved foundation milestone automatically.
