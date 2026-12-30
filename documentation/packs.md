# Starter packs

> Your own notes are the main way to fill SimpleLingo. The pack library is a **optional** shortcut so that, even if you
> add few words yourself, you always have plenty of material. Nothing is ever added unless you ask for it.

## What ships

Everything is original, written for this project and released under CC0.

- **Italian, A1 to C2, 85 packs (about 3,000 entries).** Vocabulary by theme at A1–B2, plus **more than 300 example entries at
  every level**: useful sentences, grammar with examples, idioms and proverbs, formal and literary register, and verb
  conjugations (present, passato prossimo, imperfetto, future, conditional, imperative, subjunctive, passato remoto and the
  compound tenses). The conjugations are produced by a small rule-based conjugator with explicit irregular forms, not typed by hand.
- **Pictures: 50 or more per Italian level (319 in all)**, drawn for this project from HTML and rendered to PNG (with a thumbnail each).
  They arrive as picture cards: you see the chart, and the explanation is revealed. Every level has *full conjugation sheets* (six key verbs per level, two pictures each: the whole indicative, then passato remoto, conditional, imperative and subjunctive, irregular forms in red), *verb cards* (the verb in the
  level's tenses, irregular forms in red, generated from the same conjugator as the text packs), *grammar charts*, and either
  *emoji vocabulary sheets* (A1–A2; emoji drawn with Noto Color Emoji, SIL OFL), *thematic vocabulary* (B1–B2), *illustrated idioms* (C1)
  or *proverbs by theme* and *style charts* (C2). Files live in `src/main/resources/packs/img/`.
- **English, French, German, Portuguese:** 8 packs each (A1–B1), glossed in Spanish (and English, except English itself).

| Italian level | Examples of what is inside |
|---|---|
| A1 | basic conversation, articles and plurals, prepositions and places, restaurant/shops/transport, present tense |
| A2 | passato prossimo, imperfetto and future, past-tense sentences, pronouns, comparisons, plans and invitations |
| B1 | conditional and imperative, subjunctive, conditions and subordinate clauses, combined pronouns, set phrases, verb + preposition |
| B2 | imperfect/pluperfect subjunctive, passato remoto, passive and gerund, reported speech, idioms, formal connectors |
| C1 | subjunctive nuances, idioms, proverbs, administrative language, lexical nuances, rarer compound tenses |
| C2 | literary register, less common proverbs, complex syntax, advanced idioms, stylistic nuances |

## Who gets what

- Only packs for a language you study, translated into your base language, are used.
- **Only your current level**: an A2 learner gets the A2 packs, not A1 (a learner without a level counts as A1).
- They are **installed by default** when you say your language and level, and again for the next level when you move up
  (Settings → *Starter material and level*). Earlier packs stop being offered, but their entries stay in your list.
- They can be **hidden** (the entries are paused, never deleted) and shown again.
- Entries from packs are always studied **after your own**. Entries you delete are not added back. Installing by hand skips
  what you already have.

## How the new cards are chosen

Starter entries are not introduced in file order. After your own entries, they are drawn as a mix of about **45 % words,
35 % phrases and 20 % pictures** (a phrase is a note or a card of three words or more; when a kind runs out its share goes to
the others), never more than two of a kind in a row. A batch of three or more always has a picture while any is left. Each card has an estimated difficulty (its level, its length and its
number of words); the learner's last 30 answers give a skill estimate, and cards near the matching difficulty are likelier,
so *easy* brings harder material and mistakes bring simpler material. See `NewCardPicker`.

## Format

One JSON file per pack in `src/main/resources/packs/`, named after its `id` (`<language>-<level>[-<theme>]`):

```json
{
  "id": "it-a1-cibo",
  "language": "it",
  "level": "A1",
  "title": {"es": "Italiano A1: Comida y bebida", "en": "Italian A1: Food and drink"},
  "about": "Who wrote it and where the material comes from.",
  "entries": [
    {"front": "il tè", "back": {"es": "el té", "en": "tea"}},
    {"front": "Gli articoli", "back": {"es": "Explicación…", "en": "Explanation…"}, "image": "img/it-a1-articoli.png"}
  ]
}
```

An entry with `"image"` is a picture card: `front` is its title, `back` what it says, and the file (and an optional
`<name>.thumb.png` next to it) is read from `packs/`.

`PackFilesTest` keeps the library honest: every level is covered, ids match file names, every entry has both glosses,
and no word repeats inside or across packs of a language.
