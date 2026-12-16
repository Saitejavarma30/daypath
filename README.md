# Daypath

A private Android app for one person. A model of your choice, from Claude, Gemini or
ChatGPT, plans three things, each from what you
did last time, and answers anything else you ask.

| Tab | What you get |
|---|---|
| Home | What is next in each area, and whether it is ready, being worked on or failed |
| Read | A shelf of ten sets of short idea cards to pick from, with a picture on each card. Mostly AI, some photography. New sets are written once four are finished |
| Train | The next gym session, built on machines and aimed at raising VO2 max, with photos of each movement |
| Jobs | US contract openings posted in the last 3 days, micro1 first, with applied and interview marks |
| Chat | A main chat for any question, and a thread each for Read, Train and Jobs |
| To do | Named lists of things to do, filled by typing, tapping or speaking |
| Tracker | Daily items to tick or count, where you put things ("keys are in the top drawer"), and logs of numbers such as weight |

Every message box has a microphone. What you say is written into the box for you to check and
send, so "add milk to shopping" or "where are my keys?" works from any chat. It uses the phone's own speech
recognition.

While reading, the box under each card takes a question about that card. You can also
hold a finger on any words in the card, drag to pick them out, and tap "Ask about this".
The words sit above the message box as a quote; send them alone or with a question. The
answer opens in a sheet over the card, so your place in the set is kept, and it can be
followed up there or opened in the Read thread. The same works on any reply in a chat.

The assistant has a face of sorts: a small sun rising over a line, called Daybreak. It
sits beside replies and in each area's colour, it moves while a request is being worked
on, and it greys out when one fails. It stays still when the phone is set to reduce motion.

A home screen widget shows what is next in reading, training and jobs.

## What it looks like

<table>
<tr><td width="25%" valign="top"><img src="docs/screens/home.png" alt="Home screen with a Read, Train and Jobs card"><br><b>Home</b><br>What is next in each area. To do, Tracker and Settings open from the top.</td><td width="25%" valign="top"><img src="docs/screens/read.png" alt="A shelf of reading sets with To read, Saved and Finished tabs"><br><b>Read shelf</b><br>Sets to pick from. Bookmark one to keep it; finished sets move to their own tab.</td><td width="25%" valign="top"><img src="docs/screens/set.png" alt="The opening page of one reading set"><br><b>A set</b><br>What the set covers and its cards, before you start.</td><td width="25%" valign="top"><img src="docs/screens/reader.png" alt="One idea card with a picture, a title and a short text"><br><b>A card</b><br>One idea at a time. Ask about it in the box, keep it, or mark it unclear.</td></tr>
<tr><td width="25%" valign="top"><img src="docs/screens/train.png" alt="A gym session with photos of the current exercise"><br><b>Train</b><br>The next session, one exercise at a time, with start and finish photos.</td><td width="25%" valign="top"><img src="docs/screens/jobs.png" alt="Two job openings with open, save, applied and delete buttons"><br><b>Jobs</b><br>Recent contract openings. Save, mark applied, or delete.</td><td width="25%" valign="top"><img src="docs/screens/chats.png" alt="A list of four chats: main, Read, Train and Jobs"><br><b>Chat</b><br>A main chat for anything and a thread for each area.</td><td width="25%" valign="top"><img src="docs/screens/thread.png" alt="A chat where a gym question is handed to the Train thread"><br><b>A thread</b><br>A gym question in the main chat is handed to Train.</td></tr>
<tr><td width="25%" valign="top"><img src="docs/screens/answer.png" alt="An answer about a quoted part of a card, in a sheet over the card"><br><b>Ask about this</b><br>Pick out words on a card and the answer opens over it.</td><td width="25%" valign="top"><img src="docs/screens/setup.png" alt="The first screen, asking for an API key"><br><b>First run</b><br>Paste one key. Nothing else is set up by hand.</td><td width="25%" valign="top"><img src="docs/screens/todos.png" alt="Two to-do lists with open and done items"><br><b>To do</b><br>Named lists. Add by typing, speaking or asking in chat.</td><td width="25%" valign="top"><img src="docs/screens/tracker.png" alt="Daily items with dots for the last seven days, where things are kept, and a weight log"><br><b>Tracker</b><br>Daily items, where you put things, and simple logs.</td></tr>
<tr><td width="25%" valign="top"><img src="docs/screens/home-dark.png" alt="The Home screen in the dark theme"><br><b>Dark theme</b><br>Follows the phone, or set it in Settings.</td></tr>
</table>

The pictures come from the app's screenshot tests with sample data, so they are redrawn
whenever a screen changes. The tests do not download photos, so reading cards show the
line drawing that stands in until a photo loads.

## Chat does the settings

There are no forms. The app starts with defaults (AI and photography for reading, a
machine-based VO2 max plan for training, remote contract AI engineering work for US companies) and the chat
changes them: "my left knee hurts", "more on agents", "add remote roles". A message about
reading, training or jobs in the main chat is handed to that area's thread, which sees the
main chat and can rewrite the plan. What the app currently works from is listed at the
bottom of Settings.

## It works in sequence, not by date

Nothing is scheduled to a calendar. The reading shelf stays as it is until four of its
ten sets are finished, however many days that takes; then it is filled back up. Gym
session 12 is planned when you finish session 11. If you are away for two days or two
weeks, you come back to the same shelf and the same session. The coach is told how long
the gap was and eases the load after a long break, but it never skips ahead.

The one thing that goes by the day is the Daily list on the Tracker page: things to tick
or count each day, such as water or a stretch. It shows the last seven days as dots and
keeps no streak count. "Read one set" and "Gym session" tick themselves when you finish
one. Add an item with the Add button or by telling any chat; hold an item to remove it.

## Install

Every push to `main` builds an APK with GitHub Actions and attaches it to the release
named `latest`.

1. On the phone, open the repository's Releases page and download `daypath.apk`.
2. Open the file and allow installation from the browser when Android asks.
3. Open the app and paste an API key from Claude (platform.claude.com), Gemini
   (aistudio.google.com) or OpenAI (platform.openai.com).
   The first reading set, gym session and job search start by themselves.
4. Long-press the home screen, choose Widgets, and add Daypath.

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
  reaches the limit, the next key from the same company takes over.
- If the API rejects a key, reports it out of credit, or rate-limits it, the app moves to
  the next key from the same company by itself and says why in Settings.
- The app never moves to another company's key by itself. When the chosen company has no
  usable key left and another company's key could do the work, the failed step offers
  "Retry with" that key. Saying yes also moves the model choice to that company.
- A total monthly limit (600 USD by default) stops all requests when reached.
- Spend figures are estimates from list prices and token counts, and rougher for Gemini
  and OpenAI models. Each company's console has the actual bill, and a hard spend limit
  set there is the real backstop.
- Settings shows each saved key in full and lets you replace it.
- Keys are encrypted with the Android Keystore, kept out of backups, and sent only to the
  company each one belongs to. There is no server; the app talks to the APIs directly from
  the phone.

### Choosing the model

Keys from Claude, Gemini and OpenAI can sit side by side. The chip above every message
box shows the model in use; tap it to pick another. The list holds Claude's models and
whatever each Gemini or OpenAI key reports it can use. The choice applies to the whole
app: chat, reading sets, gym sessions and the job search.

Requests go to the first usable key of the chosen model's company, and to no other
company unless you agree to it. The app starts on Claude Opus 5.5 when the first key is
a Claude key. The marks beside company names are plain letters of the app's own, not the
companies' logos.

With a Gemini key, web search runs as separate Google Search requests, and the app
follows Google's redirect links to the real page address before saving a job.

## Where things are kept

Everything is on the phone, in one SQLite file, `daypath.db`: reading sets and cards,
sessions and exercises, jobs, chat messages, spend, and what the assistant knows about you.
API keys are kept apart, encrypted. Pictures are loaded from Wikipedia (reading cards) and
from the public-domain Free Exercise DB (exercise photos) and cached on the phone.

## Build it yourself

Needs JDK 17 or newer and the Android SDK (platform 35).

```bash
./gradlew testDebugUnitTest assembleDebug
```

The APK is written to `app/build/outputs/apk/debug/app-debug.apk`.

## Layout of the code

| Path | What is there |
|---|---|
| `app/src/main/kotlin/app/daypath/ai` | Claude, Gemini and OpenAI clients, key failover, prompts, planners, the chat assistant |
| `app/src/main/kotlin/app/daypath/data` | State model, SQLite database, picture sources, encrypted key storage |
| `app/src/main/kotlin/app/daypath/ui` | Theme, icons and Compose screens |
| `app/src/main/assets/skills` | The instructions each part of the assistant works from |
| `app/src/main/assets/exercises.tsv` | Exercises that have photos, for the coach to pick from |
| `app/src/main/kotlin/app/daypath/widget` | Home screen widget |
| `app/src/main/kotlin/app/daypath/work` | Twice-daily background refresh |
| `app/src/main/assets/style_rules.txt` | Writing rules sent to the model and used by the checker |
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
