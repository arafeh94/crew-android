# Additions to the phone protocol: files (1.0.1)

Adds to `docs/phone-protocol.md` in Crew, whose rules all still count (4 MB items, untrusted on both sides, refs are opaque, never a
local path or a secret). Only additive: a 1.0 phone ignores the new parts, and this phone hides files when a PC doesn't send
`turn.files`: names stay plain text, no cards, no list. The PC agent has the last word; board, linked projects and pull requests come later.

**Rule:** the PC sends only the *list* of files. Nothing of a file, a small picture included, is sent before the person taps it, and then
only that file (of a design: only that page).

## Text

`issueText.text` and `comment.text` are Crew Markup (`Markup.cs`, `DescriptionBlocks.cs`), not plain Markdown. No change; the phone now reads all of it.

## Records

| t | k | d |
|---|---|---|
| `turn` (more) | as now | new `files:[{ref, name, folder, kind, size, how, added, removed, diff, says:[{text, line}]}]` |
| `files` | thread id | `files:[…]` (the same without `says`, each file once, newest first), `more` (true when some were left out), `at` |
| `file` | file ref, or ref + `/` + page (from 1) | `name, folder, kind, size, changed`, and what its kind needs, below |

A file of a list:
- `ref`: opaque, `[A-Za-z0-9_-]{1,64}`, the same for the same file in the whole thread. The PC keeps what it stands for.
- `name`, `folder`: the name, and the folder inside the project with `/` (`tests/checkout`; a linked chat begins with the repo). Never a drive or a home folder.
- `kind`: `design`, `picture`, `markdown`, `code` (every text file), or `other` (the phone shows its name and never asks for it). An unknown kind is `other`.
- `size` in bytes. `how`: `made`, `changed`, or `named` (the answer only names it: it gets a link, but no card and no row in the list).
- `added`, `removed`: lines, left out when unknown. `diff`: the ref that `open diff` takes now (`g-…`), left out when there is none; it is behind "Changes".
- `says`: every way the answer's `text` writes this file, exactly as it stands there: for `` `code` `` what is between the backticks, for a
  `[name](address)` link the address, for a bare path the path, each with its `:12`, `:12-20` or `#L12` ending. `line` is that first line, left out
  when there is none. The phone makes a link of exactly these and guesses nothing. Two files are never given the same text: what is unclear isn't sent.
- At most 100 files in a turn, 20 `says` in a file, 500 in `files`. Newest are kept. `files` of a turn comes with the turn's last write (`done:true`); before that it may be missing or grow.

A `file` by kind:
- `code`, `markdown`: `text`, whole up to 1 MB of UTF-8. A bigger one: a piece of whole lines around the asked `line` (or from the start), `from` = the number of its first line (1 when left out), `cut:true`.
- `picture`: `mime, w, h, data` (base64), longest side at most 2000. SVG and other formats are drawn by the PC as PNG.
- `design`: as `picture`, one page drawn by the PC, with `page` (from 1) and `pages:[{name, w, h}]` (the design's own sizes, at most 200). `k` = ref is page 1.
- `changed`: when the file was last written, on the PC's clock.

## Requests

| do | args | until |
|---|---|---|
| `open` (more) | `t:"files"`, `k`: thread id | 2 min |
| `open` (more) | `t:"file"`, `k`: ref or `ref/page`; optional `line`; optional `have`: the `changed` of the copy on the phone | 2 min |
| `ask.send` (more) | optional `file`: ref of the file the question is about; the PC tells Claude which one it is | as now |

- With `have` equal to the file's own time (and the `line` inside the piece the phone was sent) the PC answers `done` and sends no `file` again. It still counts as opened.
- The phone asks for one file per tap, or per move to the next one, never ahead.
- `failed` with one short sentence that names no path: gone ("It isn't on your PC any more"), secrets ("This file may hold secrets, so it stays on your PC."), can't be read or drawn, too big for one item.

## What the PC checks

- A ref counts only for files of that thread: made, changed or named by its own answers. The phone never sends a path.
- The file is inside the thread's project (or a repo of its link) after links are followed, checked again at every `open`.
- `.env*`, keys, certificates and other secret files get no ref and no `says`; an `open` of one is refused.

## How long

`turn.files` lives with its turn. `file` and `files` leave 7 days after they were last opened, like everything else that came after `open`; the
phone reads them offline until then. No sending to a phone while the PC is off: the phone says that the file isn't on it yet.
