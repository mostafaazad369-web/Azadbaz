# Authorized source API audit

Audit date: 2026-11-30

This is a documentation-only record of the public, first-party integration evidence checked for the sites already present in Looti Player. A search result or an undocumented endpoint is not treated as authorization.

| Site | First-party API/RSS documentation verified | App decision |
|---|---|---|
| Taktube (taktube.net) | No official public API or RSS integration documentation was verified in this review. | Keep the existing in-app browser and the narrowly scoped public-media handling already in the app. Do not invent endpoints. |
| Looti.net (looti.net) | No official public API or RSS integration documentation was verified in this review. | Browser/page-link only. |
| Luticlip (luticlip.com) | No official public API or permitted RSS integration was verified. Its published Terms of Use say content may not be reused, copied, reproduced, distributed, transmitted, broadcast, displayed, sold, licensed, or otherwise exploited without prior written consent. | Browser/page-link only unless the operator supplies written permission and official integration documentation. |

## Excluded findings

- AdultEmbed publishes a public adult-video API, but it is a separate third-party catalog, not an official API for Taktube, Looti.net, or Luticlip. Its existence does not grant rights to import or redistribute those sites' content, so it is not connected here.
- Generic player/embed APIs and unofficial scrapers are not accepted as source authorization.
- No undocumented endpoints, hidden feeds, private APIs, login-only resources, DRM-protected streams, or security/access restrictions are to be probed or bypassed.

## Admission requirements for a future connector

A source can be connected only after all of the following are verified:

1. First-party API/RSS documentation or written authorization from the content operator/rightsholder.
2. Explicit permission for the intended metadata use and playback/import workflow.
3. Stable documented fields for canonical page URL, title, poster, MIME type, and media/player URL.
4. HTTPS transport and URL validation; reject non-HTTP(S), malformed, credential-bearing, or unverified media URLs.
5. Deduplicate by canonical media URL and preserve existing library playback progress on re-import.
6. Display a useful network/invalid-link error; do not silently add an unverified item.

This audit is a review of discoverable public documentation, not a claim that no private partner API exists.
