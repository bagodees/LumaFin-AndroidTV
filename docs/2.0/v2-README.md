Copied from the private LumaFin-v2 planning repository on December 22, 2026. Its clean-room rule (below) is kept for the 2.0 rebuild: new screens are written from behavior, not translated from upstream files. Its separate-repository approach was not taken; 2.0 is built step by step in this repository.

# LumaFin v2

An independent TV client for Jellyfin, starting with an original interface and a reliable core viewing flow.

This private repository is a new implementation, not a fork of jellyfin-androidtv. Do not copy source code from the official Android TV client or the existing LumaFin v1 fork. Standard Android libraries and an appropriately licensed Jellyfin SDK may be used after dependency review. Existing features are requirements to reconsider and implement independently, not code to transplant.

LumaFin v1 remains the maintained app while v2 is explored. This repository does not replace v1 or commit to full feature parity or a release date.

## First milestone

[V2 foundation: original design and reliable playback](https://github.com/bagodees/LumaFin-v2/milestone/1)

1. [Original design and remote navigation](https://github.com/bagodees/LumaFin-v2/issues/1)
2. [Independent client foundation](https://github.com/bagodees/LumaFin-v2/issues/2)
3. [Login, browse, details, playback, and server progress](https://github.com/bagodees/LumaFin-v2/issues/3)
4. [Physical Android TV/Google TV and Fire OS validation](https://github.com/bagodees/LumaFin-v2/issues/4)

The first deliverable is a reviewable design prototype. After approval, prove the end-to-end viewing flow on real devices before expanding toward v1 coverage. Audio/subtitle selection before playback is a requirement worth preserving, with an independently designed presentation.

## Boundaries

- Connect to a Jellyfin server the user owns or is permitted to use; no bundled media or developer-hosted public library.
- Initial targets: Android TV/Google TV and Android-based Fire OS. Vega OS needs a separate platform decision.
- No assumption of better performance or unique features compared with other clients; establish benefits through prototypes and testing.
- Record dependency licenses and artwork provenance. Project licensing, package identity, signing, migration, and toolchain choices remain to be decided before publication.
- Never commit credentials, signing keys, server tokens, or personal data.