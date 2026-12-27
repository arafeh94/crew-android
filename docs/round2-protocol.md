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


# Additions for 1.1: board views, linked projects, pull requests

Same rules: additive, the PC agent has the last word, and every part stands alone. Without `board` the phone keeps its 1.0 chips, without `link` it
shows no links, without `prBoard` it keeps its 1.0 pull requests.

## Records

| t | k | d |
|---|---|---|
| `board` | `board` | `views:[view]` (in the PC's order), `view` (id of the one the PC shows; only where a new phone begins), `team:[personId]`, `groups:[{name, people:[personId]}]`, `statuses:[{name, kind, category, stage}]` (in workflow order), `statusFilters:[{name, statuses[]}]`, `types[], priorities[], epics:[{key,name}]` |
| `issue` (more) | as now | `epic:{key,name}`, `category: new/indeterminate/done`, `stage` (number, `Workflow.Stage`), `statusSince` |
| `boardFound` | the `k` of the `open` | `keys[]` (newest update first), `more` (true when the search stopped at its limit), `at`. The issues themselves follow as `issue` records |
| `link` | link id | `name, projects:[project id]` (only links that `LinkedProjects.Open` gives) |
| `thread` (more) | as now | `link` (link id) when the chat is about a linked project; `project` is then the link's name |
| `prBoard` | `prs` | `views:[{id, name, kind, keys[], more}]` in the order All open, Needs my review, My PRs, Drafts, Merged, Hidden, then the saved ones; `kind: open/review/mine/drafts/merged/hidden/saved`. `keys` are pr keys, newest update first. Hidden ones are only in Hidden |
| `pr` (more) | as now | `hidden`, `methods:[{id, name, kind: command/github, inputs:[{id,label,options[]}]}]` (commands first, then what GitHub allows, named as on the PC), `method` (id of the PC's remembered choice), `run` |

- A `view` is `{id, name, types[], statuses[], people[], filters:{priorities[], due, epics:[{key,name}], updated}, groupBy, sort}` with the values of
  `HomeView.cs`: people `me`, `unassigned`, an account id or `group:<name>`; due `overdue/today/week/none`; updated `1/7/30/-7/-30`; groupBy
  `users/status/epic/none`; sort `updated/priority/status/instatus/newest`. Left out = everything.
- `pr.run`: `{id, name, state: running/done/failed/stopped, since, steps[], text, threadId}`. `steps` are short lines, the last is the one being done, at most 20.
  `threadId` only when there is a chat of that run. Output is cleaned like a project's output. It leaves a day after it ended.
- An input's `options` are the branches of a `{branch}`; without options it is typed. `id` is opaque, never the command's text. A method's `name` is the command's title;
  a command without a title is called "Command", since its text never leaves the PC.

## Requests

| do | args | until |
|---|---|---|
| `open` (more) | `t:"board"`, `k`: the phone's own id of these filters (hex, at most 64), `view:{types, statuses, people, filters}` | 2 min |
| `ask.send` (more) | `projectId` may be a link id: the new chat is about the linked project | as now |
| `pr.hide` | `key, hidden: true/false` | 60 min |
| `pr.close` | `key, head` | 1 min |
| `pr.merge` (more) | `method`: an id of `methods`, `inputs:{id: value}`; `way` is still sent for GitHub's three | 1 min |
| `pr.stop` | `key, run` | 1 min |

- The phone filters what it has by the same rules at once, and asks the PC with `open board` when the filters can need more than it has. It never changes the PC's board or views.
- `pr.merge`, `pr.close` and `pr.stop` are not sent while the PC is off. `merge` and `close` carry the `head` that was on the screen; another one is refused. Each is done at most once.
- The PC takes only a `method` it offers for that pull request now, and fills the command itself. Typed values are data: quoted as on the PC, control characters refused, at most 200 characters.
- A merge by command: `result` is `done` as soon as it runs, `run` tells the rest. While one runs, another merge or close of that pull request is refused.
