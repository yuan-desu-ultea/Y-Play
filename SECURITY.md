# Security & Secrets Policy

## Keep Secrets, Keys, Server Lists & Sensitive Data Out of Git

Never upload or commit sensitive configuration or credentials to GitHub:

- **API keys, secret keys & OAuth tokens:** Store locally in `.env` or environment variables — never hardcode in Kotlin, JavaScript, HTML, or Gradle files.
- **Android signing credentials:** Keep `*.jks`, `*.keystore`, and `keystore.properties` strictly local on your machine or inside encrypted CI secrets.
- **Private streaming server lists & extension repos:** Keep custom Piped / Invidious / Companion server lists and private repo URLs inside gitignored `web/servers.local.json`, `servers.local.json`, `repos.local.json`, or Android `SharedPreferences`/runtime settings — never commit your live server lists to public or shared branches.
- **Local machine configuration:** Keep `local.properties` (`sdk.dir`), device serial IDs, and local media caches ignored via `.gitignore`.

### Local Web Server Configuration (Gitignored)

Copy `web/servers.example.json` to `web/servers.local.json` (ignored by Git) or set environment variables (`.env` is ignored by Git):

```bash
YPLAY_PIPED_SERVERS=https://your-piped-instance.example
YPLAY_INVIDIOUS_SERVERS=https://your-invidious-instance.example
```

If an accidental secret or private server list is ever committed, rotate the keys/credentials immediately and rewrite Git history before pushing.
