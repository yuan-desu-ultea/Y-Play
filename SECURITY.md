# Security & Local Secrets

Keep sensitive configuration out of Git:

- Never commit API keys, secret keys, OAuth tokens, `*.jks` / `*.keystore` files, `keystore.properties`, or `local.properties`.
- Keep private streaming server lists in `web/servers.local.json` or `.env` (both ignored by `.gitignore`).

Templates provided in this repository:
- [.env.example](.env.example) — copy to `.env` for local port, API key, or comma-separated `YPLAY_PIPED_SERVERS` / `YPLAY_INVIDIOUS_SERVERS`.
- [web/servers.example.json](web/servers.example.json) — copy to `web/servers.local.json` for local JSON server lists.

Release APKs uploaded for testing are signed with Android's default debug keystore (the keystore itself is not included in the repository). Sign with your own private keystore before public store release.
