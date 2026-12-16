# Daypath

A private Android app for one person. It does three things, each planned by Claude from
what you actually did last time:

| Tab | What you get |
|---|---|
| Read | Short idea cards on the subjects you study, five to seven to a set |
| Train | The next gym session, with loads set from the numbers you logged |
| Jobs | Openings found by searching the portals you list, twice a day |
| Ask | Answers to questions about any of the above |

A home screen widget shows what is next in reading, training and jobs.

## It works in sequence, not by date

Nothing is scheduled to a calendar. Reading set 5 is written when you finish set 4; gym
session 12 is planned when you finish session 11. If you are away for two days or two
weeks, you come back to the same unfinished item. The planner is told how long the gap
was, so it opens the next set with a short reminder and eases gym loads after a long
break, but it never skips ahead.

## Install

Every push to `main` builds an APK with GitHub Actions and attaches it to the release
named `latest`.

1. On the phone, open the repository's Releases page and download `daypath.apk`.
2. Open the file and allow installation from the browser when Android asks.
3. Open the app, go to Settings, and add at least one Claude API key
   (create keys at https://platform.claude.com).
4. Fill in your subjects, gym goal and the roles you want.
5. Long-press the home screen, choose Widgets, and add Daypath.

### Keeping your data across updates

Android only installs an update over an existing app when both are signed with the same
key. Without the two secrets below, each CI build is signed with a throwaway key, so you
would have to uninstall first and lose the app's data. To avoid that, create a key once:

```bash
keytool -genkeypair -keystore daypath.jks -alias daypath -keyalg RSA -keysize 2048 -validity 10000
```

```bash
base64 -w0 daypath.jks
```

In the repository's Settings, under Secrets and variables, Actions, add `KEYSTORE_BASE64`
(the output of the second command) and `KEYSTORE_PASSWORD` (the password you chose). Keep
`daypath.jks` somewhere safe and out of the repository.

## API keys and budget

- Add as many keys as you like. They are tried from the top of the list.
- Each key has a monthly limit in dollars. When the app's estimate of that key's spend
  reaches the limit, the next key takes over.
- If the API rejects a key, reports it out of credit, or rate-limits it, the app moves to
  the next key by itself and says why in Settings.
- A total monthly limit (600 USD by default) stops all requests when reached.
- Spend figures are estimates from list prices and token counts. The Claude Console has
  the actual bill, and a hard spend limit set there is the real backstop.
- Settings shows each saved key in full and lets you replace it.
- Keys are encrypted with the Android Keystore, kept out of backups, and sent only to the
  Claude API. There is no server; the app talks to the API directly from the phone.

The default model is Claude Opus 5.5. Settings also offers Sonnet 5.5, Haiku 5.5 and
Fable 5.2.

## Build it yourself

Needs JDK 17 or newer and the Android SDK (platform 35).

```bash
./gradlew testDebugUnitTest assembleDebug
```

The APK is written to `app/build/outputs/apk/debug/app-debug.apk`.

## Layout of the code

| Path | What is there |
|---|---|
| `app/src/main/kotlin/app/daypath/ai` | Claude client, key failover, prompts, planners |
| `app/src/main/kotlin/app/daypath/data` | State model, JSON store, encrypted key storage |
| `app/src/main/kotlin/app/daypath/ui` | Compose screens |
| `app/src/main/kotlin/app/daypath/widget` | Home screen widget |
| `app/src/main/kotlin/app/daypath/work` | Twice-daily background refresh |
| `app/src/main/assets/style_rules.txt` | Writing rules sent to Claude and used by the checker |
| `tools/ai_tells.py` | Checker for machine-made text and design |
| `.claude/skills/ai-tells-check` | The skill Claude Code runs before each commit |

## The AI-tells check

The interface and the generated content are held to a list of signs that make a product
read as machine-made, taken from Wikipedia's "Signs of AI writing" plus designers' notes on
generated interfaces. `tools/ai_tells.py` runs as a pre-commit hook and in CI. After
cloning, turn the hook on:

```bash
git config core.hooksPath .githooks
```
