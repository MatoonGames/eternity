# The Eternity Guide: page format

The guide is one set of pages, read two ways: in game (`/eternity guide`) and as a
standalone HTML file (`gradlew guideHtml`, or the Save button in the in-game guide). Both
read the same source, so a page is written once.

## Where pages live

`src/main/resources/assets/eternity/guide/`

- `index.txt` lists the page files to load, one per line. Before them:
  - `edition: Eternity 2.3.0 for Minecraft 1.12.2 (Forge)` says which version the guide is for.
    Both readers show it (the in-game top bar, the HTML header, the front page).
  - `category: Name | item:id` lines fix the sidebar order and give each category its picture.
    A name with ` / ` in it is a group inside the category before the slash:
    `category: The Story / Book I` is a dropdown inside The Story. A page joins a group by
    using the whole path as its category (`category: The Story / Book I`).
- `art/` holds the HTML file's pictures of each page (`<page id>.png`, `cat_<category>.png`).
  They are photographed in game: in the dev workspace, `/eternity guide save` also writes them
  to `run/guide-art/`; copy them here. The in-game guide draws its models live and doesn't use them.
- Each `*.guide` file holds any number of pages. UTF-8, LF or CRLF.

## A page

```
=== page: stones.time
title: The Time Stone
category: Infinity Stones
icon: lucraftcore:infinity_stone_time
summary: One sentence. Shown under the title, in lists and in search results.
tags: time, rewind, freeze
order: 30
spoiler: true
---
Body text...
```

- `=== page: <id>` starts a page. Ids are lowercase, dot-separated (`stones.time`).
- `title` (required), `category` (required; pages with the same category are grouped in the
  sidebar), `summary` (required, one sentence, plain text).
- `icon` (optional): an item registry name; shown on the page's buttons and tiles, and turning
  in 3D in its banner when it has no `model`.
- `model` (optional): a being to show turning in 3D in the page's banner and tile: an entity id,
  then setters to call on it, e.g. `eternity:norse setLook=9` or
  `eternity:synthezoid setVariant=ULTRON` (ints, floats, booleans and enum names).
- `tags` (optional): extra search words.
- `order` (optional, default 100): sort order inside the category, low first.
- `spoiler: true` (optional): the whole page is a story spoiler; both readers ask before
  showing it.
- `---` ends the header; everything after it until the next `=== page:` is the body.

## Body

Blocks, separated by blank lines:

| Write | Get |
|---|---|
| `# Heading` / `## Subheading` | headings |
| plain lines | a paragraph (consecutive lines are joined) |
| `- item` / `  - nested item` | bullets (two levels) |
| `1. step` | numbered steps |
| `> text` | a note callout |
| `!> text` | a warning callout |
| `?> text` | a tip callout |
| `\| a \| b \|` rows | a table; the first row is the header, no separator row needed |
| `+++ Title` ... `+++` | a collapsible detail block, closed until clicked; may contain other blocks |
| `@cmd /eternity guide` | a command line, shown monospaced with a copy button in HTML |
| `@see id, id, id` | a "See also" row of link chips |
| `@items modid:a, modid:b` | a row of item icons with their names (in game); names only in HTML |

Inline, anywhere in text:

| Write | Get |
|---|---|
| `**bold**` | bold |
| `*italic*` | italic |
| `` `code` `` | monospaced (commands, config keys, item ids) |
| `[[page.id]]` | a link, labelled with that page's title |
| `[[page.id\|label]]` | a link with your own label |
| `\|\|hidden\|\|` | an inline spoiler, revealed on click |

Unknown link targets show as plain red text in game and are reported by `gradlew guideHtml`.

## Commands

- `/eternity guide [page]` opens the guide (anyone may run it). A page can be a page id or
  `cat:<category>`; anything else is searched for.
- `/eternity guide save` writes the whole guide, with fresh photographs of its models, to
  `eternity-guide.html` in the game folder and opens it.
- F5 in the open guide reads the pages again, for writing them.
