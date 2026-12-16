---
name: ai-tells-check
description: Check this app's interface text, prompts, docs and visual design for the signs that make a product look machine-made, and fix them. Run it before every commit and after any change to screens, strings, colours, the widget, prompts or the README.
---

# AI-tells check

The owner of this app does not want it to look or read like something a model produced.
Run this check before every commit and whenever you change anything a person will see.

## Steps

1. Run the script over the whole tree:

   ```bash
   python3 tools/ai_tells.py --all
   ```

   The same script runs from `.githooks/pre-commit` on staged files. If the hook is not
   active in a fresh clone, turn it on with `git config core.hooksPath .githooks`.

2. Fix every finding by rewriting the text or changing the design. Do not swap a flagged
   word for its nearest synonym; say the plain thing. Only add `tells-ok: <reason>` to a
   line when the match is a false positive, and give the real reason.

3. Read the changed screens and copy yourself against the lists below. The script catches
   patterns; it cannot judge layout or tone.

4. Commit only when the script exits 0 and the manual pass is clean.

## Writing: what to look for

Source: Wikipedia, "Signs of AI writing". The machine-readable list lives in
`app/src/main/assets/style_rules.txt`; the app sends the same list to Claude so generated
cards, workouts and job notes follow it too. Add new words there, not in two places.

- Overused vocabulary: the words in `style_rules.txt`. One may be chance; several together
  is the strongest sign.
- Inflated significance: "stands as", "is a testament", "plays a crucial role", "setting
  the stage for", "evolving landscape".
- Trailing "-ing" analysis tacked on to a sentence: "highlighting...", "ensuring...",
  "reflecting...", "fostering...".
- Avoiding "is" and "has": "serves as", "functions as", "boasts", "features", "offers".
- Negative parallelism: "not just X, but Y", "it's not X, it's Y", "Y rather than X".
- Rule of three: lists of exactly three adjectives or three short phrases, again and again.
- Vague attribution: "experts say", "many believe", "studies show" with no source.
- Chatbot leftovers: "Of course!", "Certainly!", "I hope this helps", "Would you like...",
  "let me know", "here is a...", knowledge-cutoff disclaimers, "as an AI".
- Summaries nobody asked for: "In summary", "In conclusion", "Overall".
- Marketing voice in an app only one person uses: "unlock", "elevate", "seamless".
- Formatting: title case in headings and buttons (use sentence case), bold scattered through
  prose, bullet lists that begin with a bold label and a colon, emoji at the start of
  headings or list items, curly quotes, em dashes. Also the opposite failure: every
  sentence the same short length with only commas and full stops.
- Placeholder text left in: "[Your name]", "Lorem ipsum", "TODO: add copy".

## Design: what to look for

Wikipedia's page covers writing only. These design signs come from designers' write-ups of
generated interfaces; they are opinion, and the fashion moves, so the rule underneath is
"every visual choice was made on purpose for this app".

- Purple, indigo or violet as the brand colour; purple-to-blue gradients; any gradient
  used as decoration.
- Glass panels, background blur, glow or aurora backgrounds, 3D blobs.
- Emoji used as icons; sparkle, rocket or lightning icons to mean "smart".
- Everything in a rounded card with a soft shadow; corners above 12dp; cards inside cards.
- A centred hero with a headline, a subtitle and three feature cards.
- Small pill badges above headings; chips used as decoration.
- Default-kit look: Inter or Geist, stock component spacing, no decision about type scale.
- The newer default: cream background with a serif headline. Avoiding purple by picking
  the next most common look is the same mistake.
- Decorative motion: looping shimmer, pulsing gradients, entrance animation on every item.
- Empty states and onboarding that sell the app to its only user.

## This app's own decisions

The owner had the app designed (design canvas, December 2026) and asked for it to be built
that way. The design is the reference; where a general sign above disagrees with it, the
design wins, because it was chosen on purpose. Change this section when the owner changes
the design.

- The design is the glass design from the designer's handoff pack (December 2026),
  with Daybreak as the mark. Glass, soft colour behind it and a moving mark are signs of a
  machine-made product when they are sprinkled on; here they are the whole system and are
  kept to the few places below.
- Colour: a warm grey ground with near-black ink, inverse at night. Each area tints the
  whole screen: Read is ink on warm paper, Train is ember, Jobs is steel blue, Chat and
  Home are warm grey. Red only for errors. All tokens are in `ui/Theme.kt`; no colour
  literals in screens.
- Glass: one level only. A panel is a translucent fill with a light edge (`Modifier.glass`,
  `Block`). Never a panel inside a panel; rows inside a panel are plain. There is no
  backdrop blur.
- Gradients: only the three slow pools of the area's colour behind each screen
  (`GlowBackground`) and the presence orb. Nowhere else, and never on text or buttons.
- The presence (`ui/Presence.kt`) is the assistant: idle, listening, thinking, speaking,
  done, failed. It is the only thing that moves by itself, it stands still when the phone
  asks for less motion, and it is never used as decoration: wherever it appears it says
  what the assistant is doing there.
- Type: Newsreader for headlines and reading cards (26 sp at most), Inter for the
  interface (14 and 13 sp body, 12 sp secondary), JetBrains Mono for sets, reps, loads,
  counts and key text. Sentence case everywhere.
- Shape: pills for buttons, chips, tabs and message fields; panels 24 dp, the reading card
  28 dp, sheets 30 dp at the top, fields 16 to 18 dp. Shadow only on floating things (the
  search button, the selection menu), 6 dp at most.
- Icons: the app's own stroke set in `ui/Icons.kt`. No emoji, no sparkle icons. Company
  marks are plain letters of our own, not the companies' logos.
- States: every area shows one of ready, working, failed, nothing yet or offline, in words.
  Work in progress lists its steps. A failure names the reason and offers Retry. A key
  from another company is offered, never used without asking.
- Chips and badges carry state or a number. None are decoration.
- Pictures: real photos or diagrams (Wikipedia lead images, Free Exercise DB). Where a set
  or card has none, a plain line drawing from a fixed set of four stands in, so nothing
  is left blank. No generated art, no stock illustration.
- No setup forms. Defaults are filled in and the chat changes them.
- Voice: short and plain, second person, no exclamation marks, no cheerleading. Numbers and
  units instead of adjectives.

`tools/ai_tells.py` enforces the radius scale and the shadow limit, and flags every gradient,
blur and looping animation. The few allowed ones carry a `tells-ok:` comment with the reason.
