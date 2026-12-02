# How Logseq works

A guided tour of the Logseq code for developers and product owners who are new to it. It explains what the main parts are, what each one is for, and how they work together.

Checked against the code on 2026-12-01 (commit `2963162`). The source code and its tests are always the final word; this page explains their shape so that the code is easier to read. An illustrated version of this page, with drawn diagrams, is [how-logseq-works.html](how-logseq-works.html): open it in a browser from a clone, because GitHub shows HTML as source. Edit this Markdown file first, then regenerate the HTML page.

**If you are a product owner**, read sections 1 to 4 and 8. You can skip the file paths. Section 12 explains which rules shape what is easy or hard to build.

**If you are a developer**, read everything in order. File paths in `code` tell you where to look. Section 13 lists the first files to open for common tasks.

## 1. What Logseq is

Logseq is an app for writing notes and connecting ideas. People write in **outlines**: every line is a **block**, a block can have child blocks indented under it, and blocks live on **pages**. Every day gets its own **journal** page, so the quickest way to write something down is to open today's journal and type.

What makes Logseq different from a plain text editor is linking. When you write `[[Alice]]` or `#Project` inside a block, that block becomes connected to the page *Alice* or the tag *Project*. Links work in both directions: the *Alice* page automatically lists every block that mentions Alice. These automatic lists are called **backlinks** or **linked references**.

Blocks can also carry **properties**, which are named fields such as *status* or *deadline*, and **tags**, which work like types. For example, a block tagged `#Task` gets task fields such as status and priority. **Queries** collect every block that matches some conditions, and **Graph View** draws all the links as a network you can explore.

A whole collection of notes is called a **graph**. You can think of a graph as one notebook. A person can have several graphs, sync them between their devices, extend the app with **plugins**, publish pages as a website, and, on desktop, work with a graph from a command line or from AI tools.

> **File graphs and DB graphs.** Older versions of Logseq stored each page as a Markdown text file in a folder. This code is built around **DB graphs**: each graph is a database. Old Markdown graphs can still be imported (the importer lives in `deps/graph-parser`), and an optional **Markdown mirror** can write a readable Markdown copy of a DB graph (`src/main/frontend/worker/markdown_mirror.cljs`). Some older documents and code comments still talk about files; when they do, they usually mean the old model.

## 2. Five ideas behind the code

Most of the code makes sense once you know five ideas. Each one is explained in more depth in a later section.

### Idea 1: everything is a block

Inside the database there is no separate "page table" or "tag table". A page is a block that has a title. A tag is a page that acts as a **class**, which means it can define which properties its members have. A property is also a stored record with a name and a type. Because they are all the same kind of record, one set of tools can store, link, search and sync all of them.

A block does not contain its children the way a folder contains files. Instead, every block stores *who its parent is* and *where it sits among its siblings*. The outline you see is rebuilt from those two facts. This makes moving a block cheap: you change its parent and its position, and nothing else.

```mermaid
flowchart LR
  subgraph seen["What you see on the page"]
    direction TB
    P0["Project Apollo  #Project<br/>status: In progress"]
    P1["• Kickoff meeting with Alice"]
    P2["&nbsp;&nbsp;• Agreed on launch date"]
    P3["&nbsp;&nbsp;• Budget approved"]
    P4["• Next steps"]
    P0 --- P1 --- P2 --- P3 --- P4
  end
  subgraph stored["Stored as linked records"]
    Apollo["PAGE<br/>Project Apollo<br/>status: In progress"]
    Tag["TAG (a class)<br/>Project"]
    Kick["BLOCK<br/>Kickoff meeting with Alice"]
    Alice["PAGE<br/>Alice"]
    Agreed["BLOCK<br/>Agreed on launch date"]
    Kick -- parent --> Apollo
    Agreed -- parent --> Kick
    Apollo -- tags --> Tag
    Kick -- refs --> Alice
  end
  seen -- "stored as" --> stored
```
*The nested outline is stored as flat records. Children point up to their parent; links such as tags and refs are stored as pointers to other records. Every record also has a permanent id (a UUID), a position among its siblings, and timestamps. The core fields are defined in `deps/db/src/logseq/db/frontend/schema.cljs`.*

### Idea 2: one owner for the data — the DB worker

All reading and writing of a graph happens in one place, called the **DB worker**. The part of the app you see on screen (the UI) never changes the database itself. It asks the worker to make a change and waits to be told what changed.

A restaurant is a helpful picture. The UI is the dining room: it takes orders and serves plates. The worker is the kitchen: it is the only place where food is actually prepared. The database is the pantry, and only the kitchen goes into it. The picture stops working in one way: in Logseq the "kitchen" also tells every "dining room" exactly which plates changed, so a second window or a second device stays up to date without asking.

### Idea 3: changes are described as operations

The UI does not send "set field X of record 42 to Y". It sends a small, meaningful request called an **outliner operation**, such as `:save-block`, `:insert-blocks`, `:move-blocks`, `:indent-outdent-blocks`, `:delete-blocks`, `:set-block-property`, `:create-page` or `:rename-page`. The full list and the rules for each are in `deps/outliner/src/logseq/outliner/op.cljs`.

Using operations means the same rules apply no matter who asks for the change: the editor, a keyboard shortcut, a plugin, the command line, an AI tool or undo. It also helps sync, because when two devices change the same graph, the app can replay what each person *meant* rather than patching raw data.

### Idea 4: the screen only redraws what changed

After the worker applies a change, it works out exactly which blocks and which lists were affected and sends the UI a compact summary called a **render delta**. The UI keeps a small cache of what it is showing, applies the delta, and redraws only the blocks whose data actually changed. This is why typing stays fast even on a large page.

### Idea 5: the same engine on every platform

The worker code is the same on the web, on desktop, on phones and behind the command line. What differs is the *platform adapter*: a small layer that tells the worker how to reach storage, the network, encryption and timers on that platform (`src/main/frontend/worker/platform.cljs`, with `platform/browser.cljs` and `platform/node.cljs`). Business logic asks the adapter instead of checking "am I in a browser?" all over the code.

## 3. The big picture

This diagram shows the main parts that are running while you use Logseq, and what travels between them.

```mermaid
flowchart LR
  You([You]) --> UI["The UI<br/>src/main/frontend"]
  Plugins["Plugins & AI tools<br/>(AI via the desktop API server)"] <-- "API calls" --> UI
  UI -- "1. please change…" --> Worker["The DB worker<br/>src/main/frontend/worker"]
  Worker -- "2. this changed" --> UI
  CLI["Command line (CLI)<br/>(desktop only)"] <-- commands --> Worker
  Worker <-- "save / load" --> DB[("SQLite database<br/>on this device")]
  Worker <-- sync --> Sync["Sync server<br/>deps/db-sync"]
  Sync <--> Other["Your other devices"]
```
*Every arrow that changes data goes through the DB worker. The UI, plugins, the command line and the sync server never write to the database directly.*

### The parts, one by one

| Part | What it is for | Where the code is |
|---|---|---|
| **UI** | Shows pages, the editor, sidebars, search and settings, and turns your clicks and keystrokes into requests. It keeps short-lived screen state, such as which block you are editing, in `frontend.state`. | `src/main/frontend/components/` (screens and widgets), `src/main/frontend/handler/` (what happens on each action), `src/main/frontend/state.cljs` |
| **DB worker** | Holds the graph in memory, applies every change, saves it, keeps the search index current, runs queries, sync, import, export, undo and redo. It runs in the background so that heavy work never freezes the screen. | `src/main/frontend/worker/` |
| **SQLite database** | Keeps the graph safe on the device between sessions. | Read and written only by the worker. |
| **Sync server** | Receives changes from each device, puts them in one order, stores them, and tells the other devices to fetch them. | `deps/db-sync/` (runs on Cloudflare; a Node.js version exists for self-hosting) |
| **Plugins** | Third-party add-ons. They run isolated from the app and use a published SDK. | `libs/` (the SDK), `src/main/logseq/api.cljs` (what plugins may call) |
| **Command line (CLI)** | Lets scripts read and change a graph without opening the app window, by talking to the worker process directly. | `cli/` |
| **AI tools** | Let AI assistants work with the graph open in the desktop app. Their requests go to a local API server, which passes them to the UI, so they follow the same path as plugins. | `src/electron/electron/server.cljs`, `src/electron/electron/mcp_server.cljs` |

## 4. Where it runs: web, desktop, phone and command line

Logseq ships on four kinds of platform. They share the UI code and the worker code, but they place the worker and the database in different spots.

```mermaid
flowchart TB
  subgraph Web["Web browser"]
    W1["UI in a browser tab"] <-- messages --> W2["Web Worker"] <--> W3[("SQLite in OPFS")]
  end
  subgraph Desk["Desktop app"]
    D1["UI in an Electron window"] <-- "local HTTP" --> D2["db-worker-node<br/>one per open graph"] <--> D3[("SQLite file under<br/>~/logseq/graphs/")]
  end
  subgraph Phone["Phone app"]
    P1["UI in the app's web view<br/>(Capacitor)"] <-- messages --> P2["Web Worker"] <--> P3[("SQLite in OPFS")]
  end
  subgraph Cmd["Command line"]
    C1["Commands in a terminal<br/>(OCaml compiled to JS)"] <-- "local HTTP" --> C2["db-worker-node<br/>same as desktop"] <--> C3[("same graph files<br/>as desktop")]
  end
```
*The browser and the phone keep the worker inside the app, while the desktop app and the command line share one separate worker process per graph. That shared process is what lets the command line work on the same graph the desktop app has open.*

### Why the desktop app uses a separate worker process

On desktop, the Electron main process (`src/electron/electron/db_worker.cljs`) starts a background process called **db-worker-node** for each open graph (`src/main/frontend/worker/db_worker_node.cljs`). It is a tiny web server that only listens on your own computer (`127.0.0.1`). The window talks to it over HTTP and receives live updates as a stream of events (`src/main/frontend/persist_db/remote.cljs`).

This design has three benefits. The command line can use the very same process, so it never fights with the app over the database. The graph keeps running safely if a window reloads. And the data is a normal SQLite file on disk, which can be backed up: the desktop app makes an automatic backup every hour for open graphs and keeps the latest 12.

> **One writer per graph.** A graph must never have two worker processes writing to it at the same time, because they could overwrite each other's changes. To prevent this, a worker first takes a lock: it opens a small SQLite file called `lock.sqlite` and holds a write transaction on it until it shuts down. A second worker cannot take the same lock, so it knows to use the existing one instead. The process start-up and lock logic live in `deps/graph-lifecycle/` and `src/main/logseq/cli/server.cljs`.

### Browser and phone

In a browser tab and in the phone app, the worker runs as a **Web Worker**, which is a background thread the browser provides (`src/main/frontend/worker/db_worker.cljs`). It stores the database with the official SQLite build for the web (`@sqlite.org/sqlite-wasm`) inside **OPFS**, a private file area each website or app gets. The UI talks to it through `src/main/frontend/persist_db/browser.cljs`. The phone app is the same web code packaged by **Capacitor**, with phone-specific screens in `src/main/mobile/` and native projects in `android/` and `ios/`.

### Command line

The `logseq` command-line tool is written in **OCaml** and compiled to JavaScript with Melange (`cli/`). It does not contain its own copy of the database logic. It finds or starts the same db-worker-node process the desktop app uses, sends it requests, and formats the answers as tables, JSON or EDN. The command reference is in `docs/cli/logseq-cli.md`.

## 5. A tour of the repository

The repository is one large project with several smaller libraries inside it. The libraries in `deps/` are shared building blocks. The apps on top use them. Lower layers never depend on higher ones, which keeps the core logic usable from the app, the command line, tests and the servers alike.

```mermaid
flowchart TB
  subgraph Apps["Apps — what gets shipped"]
    A1["Main app<br/>src/main/frontend"]
    A2["Desktop shell<br/>src/electron"]
    A3["Phone app<br/>src/main/mobile"]
    A4["Command line<br/>cli/"]
    A5["Cloud servers<br/>deps/db-sync, deps/publish"]
  end
  subgraph Libs["Shared libraries"]
    L1["Outliner rules<br/>deps/outliner"]
    L2["Graph importer<br/>deps/graph-parser"]
    L3["Static export<br/>deps/publishing"]
    L4["UI kit<br/>deps/shui"]
    L5["Graph lifecycle<br/>deps/graph-lifecycle"]
  end
  DBL["Data foundation: schema, built-in properties and classes, validation, queries<br/>deps/db"]
  Common["Common helpers shared by everything<br/>deps/common"]
  Apps -- uses --> Libs -- uses --> DBL -- uses --> Common
```
*The rules for how data looks (`deps/db`) and how it may change (`deps/outliner`) sit in libraries, not in the app. The app, the servers and the tests all reuse them. The OCaml command line reuses them at run time through the db-worker-node process.*

### Top-level folders

| Folder | What is in it |
|---|---|
| `src/main/frontend/` | The main app: UI components, action handlers, app state, and the DB worker. |
| `src/main/mobile/` | Phone-only screens and behaviour, such as bottom tabs, navigation and voice notes. |
| `src/main/logseq/` | The API that plugins call (`api.cljs`, `api/`, `sdk/`) and the shared code that starts and finds worker processes (`cli/server.cljs`). |
| `src/electron/` | The desktop shell: windows, menus, auto-update, backups, keychain access, the local API server and the AI tool (MCP) endpoint. |
| `src/resources/` | Resources bundled with the app, including the translation dictionaries in `dicts/`. |
| `src/test/` | Unit tests for the app and worker. |
| `deps/` | The shared libraries shown in the diagram above, plus the sync server (`db-sync`) and page-publishing server (`publish`). |
| `cli/` | The OCaml command-line tool. |
| `libs/` | The `@logseq/libs` SDK that plugin authors install. |
| `android/`, `ios/` | Native phone projects that wrap the web app. |
| `clj-e2e/`, `cli-e2e/` | End-to-end tests that drive the real app and the real command line. |
| `resources/`, `public/` | Static files such as icons, fonts and the HTML shell. |
| `scripts/`, `bin/` | Developer scripts. |
| `docs/` | Developer documentation, architecture decision records in `docs/adr/`, and engineering guides in `docs/agent-guide/`. |

### Inside `src/main/frontend/`

| Folder or file | Role |
|---|---|
| `core.cljs` | Where the app starts in the browser and desktop window. |
| `components/` | Everything you see: blocks (`block.cljs`), pages, journals, sidebars, search (`cmdk/`), settings, property editors, queries, Graph View. |
| `handler/` | What happens when you act: editing (`editor.cljs`), pages, properties, plugins, routing, export, sync controls. |
| `state.cljs` | Short-lived UI state, such as the current graph, the block being edited, open dialogs and settings. |
| `db/` | The UI's view of the database: the subscription store that applies render deltas (`subs.cljs`), the React hooks that read it (`hooks.cljs`), and the code that sends operations to the worker (`transact.cljs`). |
| `persist_db/` | How the UI reaches the worker: `browser.cljs` for Web Workers, `remote.cljs` for db-worker-node on desktop. |
| `worker/` | The DB worker: graph open and close (`db_core.cljs`), request handlers (`handler/`), the change listener (`db_listener.cljs`), render deltas, search, sync (`sync/`), undo and redo, migrations (`db/migrate.cljs`), export, Graph View data. |
| `common/` | Code shared by the UI and the worker, including the request mechanism between them (`common/thread_api.cljc`). |
| `modules/` | Cross-cutting features: keyboard shortcuts (`shortcut/`), layout, outliner helpers, error and usage reporting (`instrumentation/`). |
| `extensions/` | Larger embedded features, such as the Graph View renderer, PDF viewing, code blocks, maths (LaTeX), flashcards and Zotero import. |
| `routes.cljs` | The map from URLs to screens. |

## 6. Following one edit from keystroke to screen

The best way to understand the app is to follow one small action all the way through. Here is what happens when you type a word into a block and the block is saved.

```mermaid
flowchart LR
  subgraph UIlane["UI (main thread)"]
    direction TB
    S1["1 You type in a block<br/>components/block.cljs, handler/editor.cljs"]
    S2["2 The editor builds an operation<br/>[:save-block …] in db/transact.cljs"]
    S3["3 It is sent to the worker<br/>:thread-api/apply-outliner-ops"]
    S7["7 Only affected blocks redraw<br/>db/subs.cljs, db/hooks.cljs"]
    S1 --> S2 --> S3
  end
  subgraph WKlane["DB worker (background)"]
    direction TB
    S4["4 Outliner checks it and commits it<br/>deps/outliner → DataScript → SQLite"]
    S5["5 Listeners react to the change<br/>search index, sync queue, Markdown mirror"]
    S6["6 A render delta lists what changed<br/>worker/render_delta.cljs"]
    S4 --> S5 --> S6
  end
  S3 -- request --> S4
  S6 -- delta --> S7
```
*The change is committed once, in the worker, and the screen is updated from that single committed result. There is no second "guess" copy of the data in the UI that could drift out of step.*

1. **You type.** The block on screen is a React component in `src/main/frontend/components/block.cljs`. While you type, the text lives in the editor; when the editor saves the block, it calls the editing handler in `src/main/frontend/handler/editor.cljs`.
2. **The handler builds an operation.** It describes the change as an outliner operation, here `:save-block` with the block's id and new text. `apply-outliner-ops` in `src/main/frontend/db/transact.cljs` adds some context, such as which block is being edited (needed for undo), and puts the request in a queue so that changes to one graph are sent in order.
3. **The request goes to the worker.** The UI calls `state/<invoke-db-worker` with the request name `:thread-api/apply-outliner-ops`. Every request the worker accepts is declared with `def-thread-api`, so searching the code for a request name finds its handler. This one is in `src/main/frontend/worker/handler/transaction.cljs`.
4. **The worker checks and commits.** The outliner library (`deps/outliner`) checks that the operation is valid and turns it into one database **transaction**: a set of facts to add or remove that either all happen or none happen. The transaction is applied to the in-memory database (DataScript), which writes the changed parts to SQLite.
5. **Listeners react.** After the commit, `src/main/frontend/worker/db_listener.cljs` runs follow-up jobs on the committed change: updating the search index, queuing the change for sync, and updating the Markdown mirror. If one of these jobs fails, the error is reported, but the committed change is not rolled back.
6. **The worker builds a render delta.** `render_affected_keys.cljs` works out exactly which cached views are affected, and `render_delta.cljs` packs the new versions of the changed blocks, the deleted blocks and the changed child lists into one delta. The delta carries a revision number so the UI can ignore anything older than what it already shows.
7. **The UI redraws only what changed.** The subscription store in `src/main/frontend/db/subs.cljs` applies the delta, and components read data through hooks in `src/main/frontend/db/hooks.cljs`. Only components whose data actually changed are asked to redraw. Other open windows receive the same broadcast, which is how they stay in step.

**Undo and redo** follow the same path in reverse. The worker records each change together with how to reverse it (`src/main/frontend/worker/undo_redo.cljs`), so undo is just another change that flows through steps 4 to 7.

## 7. Where data lives

A graph lives in two forms at once, and it helps to keep them apart.

- **In memory, as DataScript.** DataScript is an in-memory database that stores everything as small facts of the form *record, field, value* (for example: *block 42, title, "Kickoff meeting"*). It can answer rich questions with a query language called **Datalog**. Logseq uses its own copy (a fork) of DataScript.
- **On disk, as SQLite.** DataScript can save itself to pluggable storage. The worker plugs in SQLite, which keeps DataScript's data in a single table called `kvs` (`deps/db/src/logseq/db/common/sqlite.cljs`, `src/main/frontend/worker/db_core.cljs`). SQLite is not queried with SQL for notes; it is the safe box DataScript lives in.

Next to the main database, the worker keeps two helper databases that can be rebuilt or are only needed locally: a **search database** with a full-text index (`src/main/frontend/worker/search.cljs`), and a **client-ops database** that holds changes waiting to be synced and sync bookkeeping (`src/main/frontend/worker/sync/client_op.cljs`). Attachments such as images and PDFs are handled as separate asset files rather than inside the notes database, and sync moves them through separate file storage.

### The schema and how it changes

The **schema** is the list of fields the database knows about, such as `:block/title`, `:block/parent`, `:block/order`, `:block/page`, `:block/refs` and `:block/tags` (`deps/db/src/logseq/db/frontend/schema.cljs`). Built-in properties and built-in classes, such as Task and its status and priority, are listed in `deps/db/src/logseq/db/frontend/property.cljs` and `class.cljs`. The schema has a version number; when it changes, a **migration** in `src/main/frontend/worker/db/migrate.cljs` upgrades existing graphs the next time they open.

### Backups

Backups are made with SQLite's own backup feature, never by copying a live file, because a copy taken mid-write could be broken. Each backup goes in the graph's `backup/` folder with a small description file. The desktop app and the command line share this layout.

## 8. Sync between devices

Sync keeps the same graph up to date on several devices. The server lives in `deps/db-sync/` and normally runs on Cloudflare. The client side lives in the worker, in `src/main/frontend/worker/sync/`.

```mermaid
flowchart LR
  subgraph Laptop
    LW["DB worker"]
    LQ[("changes waiting to be sent<br/>(client ops)")]
  end
  subgraph Cloud["Sync server (Cloudflare)"]
    direction TB
    Door["Front door (Worker)<br/>checks sign-in and graph access"]
    Room["Graph room (Durable Object)<br/>one per graph; orders changes, counts them (t)"]
    Store[("Storage: SQLite (D1 / DO),<br/>attachments in R2")]
    Door --> Room <--> Store
  end
  subgraph Phone
    PW["DB worker"]
    PQ[("local copy, up to date at t = 41")]
  end
  LW -- "1 send" --> Room
  Room -- "2 ok, t = 42" --> LW
  Room -- "3 changed" --> PW
  PW -- "4 pull" --> Room
```
*The server does not merge edits itself. It only decides one order for all changes to a graph, numbered by a counter called t. Each device is responsible for fitting its own unsent changes on top of that order.*

### The normal case

1. **Send.** When you change something, the worker stores the change in its client-ops queue. The sync client sends queued changes over a WebSocket (a connection that stays open) as a `tx/batch` message. The message says "these changes are based on the server state at *t* = 41".
2. **Accept.** All traffic for one graph goes to that graph's **room** (a Cloudflare Durable Object), which handles one request at a time. If the device really was up to date at 41, the room stores the changes, moves the counter to 42 and replies `tx/batch/ok`.
3. **Notify.** The room tells every other connected device that the graph changed.
4. **Pull.** Each other device asks for "everything since 41", applies it in its own worker, and its UI updates through the normal render-delta path.

### When two devices edit at the same time

Suppose the phone also made a change while it was at *t* = 41. When it sends that change, the server is already at 42, so it answers `tx/reject` with the current *t*. The phone then **rebases**: it temporarily takes back its own unsent changes, applies the changes it missed, and then replays its own *operations* (not raw data) on top. Because operations describe intent, such as "move this block under that one", replaying them usually gives the result people expect. The decision record for this design is `docs/adr/0010-op-driven-client-rebase.md`. The client must never just resend the same rejected batch.

### Safety features

- **Checksums.** Both sides keep a fingerprint of the graph's content (`deps/db-sync/src/logseq/db_sync/checksum.cljs`). When both are at the same *t*, the fingerprints must match; a mismatch means the copies have drifted and is logged for investigation.
- **End-to-end encryption (optional).** A graph can be encrypted on the device before it is sent, so the server stores data it cannot read (`src/main/frontend/worker/sync/crypt.cljs`, `docs/adr/0003-optional-sync-graph-encryption.md`). The encryption password is never stored as plain text.
- **Large changes.** Very large changes, such as an import, are split into ordered chunks so no single request is too big, while still counting as one logical change.
- **Fail closed.** Invalid sign-in, missing access, a stale *t*, or a malformed change is refused rather than guessed at.

### The server also offers an API

Besides sync, the server has a REST API under `/api/v1` for pages, blocks, properties, tasks, tags, assets and search, so outside programs can work with a synced graph. A thin MCP layer on top lets AI assistants such as ChatGPT use the same API (`deps/db-sync/worker/entry.mjs`). These endpoints follow the same outliner rules as the app. They cannot read encrypted graphs, because the server has no key. A Node.js adapter lets people run the sync server on their own machine (`docs/adr/0001-nodejs-db-sync-server-adapter.md`).

## 9. Search, queries and Graph View

### Search

Search runs in the worker. Each block's text is indexed in SQLite's full-text search engine (FTS5) with a *trigram* tokenizer, which matches any three-letter piece of a word, so partial words and many languages work (`src/main/frontend/worker/search.cljs`). The index is updated by a listener after every committed change, as in step 5 of the edit path. The search box you type into is in `src/main/frontend/components/cmdk/`.

On desktop, search can also be **semantic**: it finds blocks with similar meaning, not only matching words. An embedding server in the desktop app turns each block's text into a list of numbers that represents its meaning (`src/electron/electron/embedding_server.cljs`), and a vector index finds the closest ones. Exact keyword matches are always ranked above weak meaning-based matches.

### Queries

Queries let people put live lists into their notes, such as "all tasks tagged #ProjectApollo that are not done". Simple queries are written in a small, friendly query language that is translated into Datalog (`src/main/frontend/worker/query_dsl.cljs`, `deps/db/src/logseq/db/frontend/query_dsl.cljs`). Advanced users can write Datalog directly. Queries run in the worker, and their results are cached and refreshed through the same render-delta mechanism as blocks.

### Graph View

Graph View draws pages and tags as dots and their links as lines. The worker builds a plain list of dots and lines from tags, references, reference-type properties and class inheritance (`src/main/frontend/worker/graph_view.cljs`), and the UI draws it with the Pixi graphics library (`src/main/frontend/extensions/graph/pixi.cljs`). On very large graphs it limits the number of lines so the view stays responsive.

## 10. Plugins, the API and publishing

### Plugins

Plugins are add-ons written by other people in JavaScript or TypeScript. They are installed from a marketplace or a folder and run isolated from the app, usually inside a sandboxed frame, so a faulty plugin cannot break the app. They use the `@logseq/libs` SDK (`libs/`) to call the app's API, which is defined in `src/main/logseq/api.cljs` and `src/main/logseq/api/`. Plugin loading and settings are handled in `src/main/frontend/handler/plugin.cljs`.

### Desktop API server and AI tools

The desktop app can run a small local API server (`src/electron/electron/server.cljs`) that lets programs on the same computer call the same API plugins use. It also exposes an **MCP** endpoint (`src/electron/electron/mcp_server.cljs`), the standard way AI assistants connect to tools. Both pass each call to the app window, which handles it like a plugin's request and sends any change to the worker. So the desktop app must be open for them to work, unlike the command line.

### Publishing

There are two ways to put notes on the web. **Static export** (`deps/publishing/`) builds a read-only website from a graph. **Page publishing** (`deps/publish/` and the worker's `publish.cljs`) uploads selected pages to a Cloudflare service that serves them.

## 11. Tech stack, data systems and how they connect

Most of Logseq is written in **ClojureScript**, a dialect of the Lisp-family language Clojure that compiles to JavaScript. If you are new to it, the main thing to know is that code is written as nested lists in parentheses, data is usually immutable (changing it creates a new version instead of editing the old one), and maps with keyword keys such as `{:block/title "Hello"}` are used everywhere.

| Piece | Technology | What it does here |
|---|---|---|
| Main language | ClojureScript | The app, the worker, the shared libraries and the sync server. |
| Compiler | shadow-cljs (`shadow-cljs.edn`) | Turns ClojureScript into JavaScript. It defines separate builds: `app`, `db-worker`, `db-worker-node`, `electron`, `mobile`, `publishing` and `test`. |
| Screens | React, written with HSX (a ClojureScript syntax for React), Tailwind CSS and Base UI | All visible UI. Shared widgets are in `deps/shui`. |
| In-memory database | DataScript (Logseq's fork), queried with Datalog | Holds the graph in the worker. |
| Storage | SQLite: `@sqlite.org/sqlite-wasm` in browsers, Node's built-in SQLite on desktop | Saves the graph and the search index. |
| Desktop | Electron | Windows, menus, file access, starting worker processes. |
| Phones | Capacitor | Wraps the web app as iOS and Android apps. |
| Command line | OCaml, compiled with Dune, Melange and Vite | The `logseq` CLI. |
| Cloud | Cloudflare Workers, Durable Objects, D1 and R2 | Sync, the public API and page publishing. |
| Graph drawing | Pixi | Graph View. |
| Tooling | pnpm, Gulp, Babashka (`bb`) | Installing packages, copying assets, and running developer tasks. |

### The core dependencies, briefly

These libraries and services appear in almost every part of the code. Each entry says what it is, what Logseq uses it for, and the one idea to keep in mind before you change code that uses it. Exact versions are in `package.json`, `deps.edn` and `resources/package.json`.

**DataScript and Datalog.** DataScript is an in-memory database that stores facts of the form *entity, attribute, value*. The idea to keep in mind: a database value never changes in place. A transaction produces a new database value, so code that kept an older value keeps seeing older data. You read one record with `d/entity`, a shaped tree with `d/pull`, and anything else with a Datalog query, `d/q`. Logseq uses its own fork, pinned in `deps.edn`, and only the DB worker holds the real database.

**Transit.** Transit sends Clojure data, such as keywords, sets, dates and UUIDs, as JSON text without losing the type of each value. Almost every boundary uses it: the UI and the worker, the desktop app and its worker process, Electron's main process and the window, and the transaction data inside sync messages. A value Transit can't encode, such as a function, causes an error when it is sent, far from where it was made.

**Comlink.** Comlink makes a Web Worker look like an object whose methods you can call. The UI wraps the worker in `src/main/frontend/persist_db/browser.cljs`, and the worker exposes its thread API in `src/main/frontend/worker/db_worker.cljs`. Every call crosses a thread boundary, so every call returns a promise.

**Promesa.** Promesa brings promises to ClojureScript. Its `p/let` reads like an ordinary `let` but waits for each promise in turn. Nearly every request to the worker is asynchronous, so you will see `p/let` wherever the UI asks the worker for something.

**React, HSX and rfx.** React draws the screen from data and redraws only what changed. Logseq writes its React components in ClojureScript with HSX (`hsx/defc`), which replaced the older Rum library (`docs/adr/0019-replace-rum-with-hsx.md`). It keeps app-wide screen state with rfx (`docs/adr/0021-rfx-managed-frontend-state.md`). Older discussions and examples may still mention Rum; the code no longer uses it.

**Malli.** Malli describes the expected shape of data as a schema and checks values against it. Logseq uses it to validate the graph's data (`deps/db/src/logseq/db/frontend/malli_schema.cljs`) and every sync message (`deps/db-sync/src/logseq/db_sync/malli_schema.cljs`).

**SQLite: sqlite-wasm and `node:sqlite`.** SQLite is a database engine that keeps a whole database in one file. In the browser and the phone app it runs as WebAssembly (`@sqlite.org/sqlite-wasm`) and keeps its files in OPFS through the "SAH pool" VFS (`src/main/frontend/worker/platform/browser.cljs`). On desktop, the worker process uses the SQLite built into Node.js (`src/main/frontend/worker/platform/node.cljs`). The idea to keep in mind: notes are not queried with SQL. The main database is DataScript's storage, a single key-value table called `kvs`. Hand-written SQL appears mainly in the search index (FTS5 with trigram matching, `src/main/frontend/worker/search.cljs`) and in the sync bookkeeping tables.

**Electron.** Electron builds a desktop app from a web page plus Node.js. Its *main process* owns windows, menus and files (`src/electron/`); each window is a *renderer process* running the same web app as the browser. They talk over IPC: the page calls `window.apis`, defined in `resources/js/preload.js`, and the main process answers on the `main` channel (`src/electron/electron/handler.cljs`). The main process also starts each graph's worker process and runs the local API and MCP server (`src/electron/electron/server.cljs`).

**Cloudflare Workers, Durable Objects, D1 and R2.** The sync server runs on Cloudflare rather than on machines Logseq manages. A Worker is server code that Cloudflare runs on request; Logseq's starts at `deps/db-sync/worker/entry.mjs`. A Durable Object is one named instance with its own private SQLite storage that handles one request at a time. Each synced graph gets one (`SyncDO`), which holds the graph's data and its change log. D1 is Cloudflare's hosted SQLite database, used for accounts, graph membership and keys. R2 is its file storage, used for assets. All four are wired up in `deps/db-sync/worker/wrangler.toml`.

**Amazon Cognito and JWTs.** Sign-in uses Amazon Cognito, Amazon's hosted account service, through the AWS Amplify library in the UI (`src/main/frontend/components/user/login.cljs`). Cognito hands back a JWT: a signed token that says who you are and expires after a while. The worker sends it when it opens the sync connection and refreshes it when needed (`src/main/frontend/worker/sync/auth.cljs`). The sync server checks its signature against Cognito's published keys. Scripts can use a personal access token instead (`docs/adr/0023-db-sync-personal-access-tokens.md`).

**Also used, for specific features:** CodeMirror 5 for code blocks, PDF.js for the PDF viewer, KaTeX for math, Pixi.js with d3-force and graphology for Graph View, mldoc for parsing Markdown and Org-mode text, SCI (Small Clojure Interpreter) for queries and macros that contain code, the FSRS scheduler for flashcards, and Sentry for error reports.

### How the data systems connect

Your notes are kept in a few places, each for a reason. On a device, one engine, the DB worker, is the only thing that reads and writes them; everything else asks it by message. In the cloud, the sync server keeps one copy of each synced graph, a small database of who may open what, and a store for attachments. The two diagrams show what travels between these places and in what form.

```mermaid
flowchart LR
  Plugins["Plugins (sandboxed iframes)"] <-->|"postMessage (Postmate)"| UI["App window (UI): React + HSX"]
  UI <-->|"browser, phone: Comlink + Transit / desktop: HTTP + SSE, Transit"| Worker["DB worker: DataScript in memory"]
  CLI["Command line"] <-->|"HTTP /v1/invoke, SSE /v1/events"| Worker
  UI <-->|"IPC, Transit"| Main["Desktop shell: Electron main, local API + MCP server"]
  Main -.->|"starts and stops"| Worker
  Worker <-->|"kvs rows, search index rows"| Files[("SQLite files: db, search, client-ops")]
  Worker <-->|"WebSocket: JSON + Transit"| Sync["Sync server (Cloudflare)"]
```
*On one device, only the DB worker touches the SQLite files; everything else reaches the data by message, and the messages carry Transit almost everywhere.*

```mermaid
flowchart LR
  Device["Your device: DB worker with its sync client"] <-->|"sign in, gets a JWT"| Cognito["Amazon Cognito"]
  Device <-->|"WebSocket: JSON + Transit"| SyncW["Sync Worker: checks token and access"]
  Device -->|"assets: HTTPS PUT"| SyncW
  SyncW -->|"verifies the JWT with Cognito's keys"| Cognito
  SyncW -->|"changes for one graph"| DO["Durable Object per graph: own SQLite with kvs, tx_log, sync_meta"]
  SyncW -->|"access check"| D1[("D1: graphs, users, members, encryption keys, access tokens")]
  SyncW -->|"asset files"| R2[("R2: images, PDFs, attachments")]
```
*In the cloud, each graph's data lives in that graph's own Durable Object; D1 only records who may open what, and R2 only holds attachment files.*

| Data system | What it holds | Who reads and writes it | Reached over |
|---|---|---|---|
| DataScript, in memory | The open graph, as facts | The DB worker only | Calls inside the worker |
| `db.sqlite` | The graph on disk: DataScript's data in the `kvs` table | DB worker | sqlite-wasm in OPFS (browser, phone); `node:sqlite` in the graph's folder under `~/logseq/graphs/` (desktop) |
| `search/db.sqlite` | The full-text search index (FTS5, trigram) | DB worker | Same as `db.sqlite` |
| Client-ops database | Changes waiting to be synced, sync bookkeeping and conflicts | The worker's sync client | Same as `db.sqlite` |
| `search/vector` (desktop) | Numbers describing what each block means, for semantic search | DB worker, with vectors from a local Python embedding service (`src/electron/electron/embedding_server.cljs`) | The zvec library; HTTP to the embedding service |
| Asset files | Images, PDFs and other attachments | UI and DB worker | `assets/` in the graph folder (desktop); a lightning-fs file system (browser) |
| Durable Object storage | Each synced graph's data (`kvs`) and change log (`tx_log`) | The graph's `SyncDO` | WebSocket, through the Sync Worker |
| D1 | Graphs, users, members, encryption keys, access tokens | Sync Worker | Cloudflare binding `DB` |
| R2 | Synced asset files | Sync Worker | HTTPS `PUT` and `GET` on `/assets/` |
| Amazon Cognito | User accounts | UI signs in through Amplify; the worker refreshes the token; the server verifies it | HTTPS (OAuth) |

In one sentence: inside a device, messages are Transit text; to the sync server, they are JSON with Transit inside; attachments travel as plain files over HTTPS.

### Running it locally

The full setup is in `docs/develop-logseq.md`. The short version for the browser app is:

```sh
pnpm install
pnpm watch
```

Then open `http://localhost:3001`. For the desktop app, keep `pnpm watch` running and start Electron with `pnpm dev-electron-app`. To run the linters and unit tests, use `bb dev:lint-and-test`; to run one test, use `bb dev:test -v <namespace/test-name>`.

## 12. Ground rules that shape the code

A few rules appear again and again in reviews and in `AGENTS.md`. They explain why some features take more work than they first seem to.

- **The worker is the only authority.** The UI must not keep its own "optimistic" copy of the data that it changes before the worker agrees. This is why a new editing feature is usually built as an outliner operation in the worker plus a small UI part, not as UI code alone.
- **One writer per graph.** Two processes must never write the same graph. Features that touch graphs from outside the app go through the existing worker: the CLI talks to the worker process directly, and AI tools go through the app's API.
- **Every change goes through outliner operations.** APIs, the CLI and AI tools must not write raw database facts. This keeps validation, undo and sync rebase working for every source of change.
- **Every cached view needs an exact refresh rule.** If a feature adds a new kind of cached list to the screen, it also needs a rule saying which changes refresh it; otherwise the screen will show stale data.
- **Fail fast instead of guessing.** Invalid internal state should raise an error, not be hidden by a default value. Old compatibility paths are removed rather than extended.
- **Database changes need care.** New built-in properties go in `logseq.db.frontend.property/built-in-properties`; schema changes need a migration; changes to the sync server's own tables need an SQL migration in `deps/db-sync/worker/migrations/`.
- **All visible text is translatable.** UI text comes from the dictionaries in `src/resources/dicts/` (English in `en.edn`), following `docs/i18n-key-naming.md`.

## 13. Where to start for common tasks

| I want to… | Start reading |
|---|---|
| Change how a block looks | `src/main/frontend/components/block.cljs` and its CSS `block.css` |
| Change what a key or editing command does | `src/main/frontend/handler/editor.cljs`, `src/main/frontend/modules/shortcut/` |
| Change the rules for moving, indenting or deleting blocks | `deps/outliner/src/logseq/outliner/` (`op.cljs`, `core.cljs`) |
| Add a built-in property or class | `deps/db/src/logseq/db/frontend/property.cljs`, `class.cljs`, and a migration in `src/main/frontend/worker/db/migrate.cljs` |
| Add a new request the UI can send to the worker | A `def-thread-api` in `src/main/frontend/worker/handler/`, called with `state/<invoke-db-worker` |
| Understand why the screen did or did not refresh | `src/main/frontend/worker/render_affected_keys.cljs`, `render_delta.cljs`, `src/main/frontend/db/subs.cljs` |
| Fix a sync problem | `src/main/frontend/worker/sync/` (client) and `deps/db-sync/src/logseq/db_sync/` (server); see `docs/sync/` and the ADRs in `docs/adr/` |
| Work on search | `src/main/frontend/worker/search.cljs`, `src/main/frontend/components/cmdk/` |
| Change desktop-only behaviour | `src/electron/electron/` (start with `core.cljs`) |
| Change phone-only behaviour | `src/main/mobile/` (start with `core.cljs`) |
| Add a CLI command | `cli/lib/command_registry.ml`, `cli/lib/cli_action.ml`; read `cli/AGENTS.md` first |
| Expose something to plugins | `src/main/logseq/api.cljs` and `libs/` |
| Add or change UI text | `src/resources/dicts/en.edn` and `docs/i18n-key-naming.md` |

## 14. Glossary and acronyms

- **Asset**: a file attached to a note, such as an image or a PDF.
- **Backlinks (linked references)**: the automatic list on a page of every block that links to it.
- **Block**: one bullet in an outline, and the basic record in the database. Pages, tags and properties are special kinds of block.
- **Capacitor**: a tool that packages a web app as a native iOS or Android app.
- **Checksum**: a short fingerprint of data. If two copies have different checksums, they differ.
- **Class**: a tag that defines a type, such as Task, including which properties its members have. Classes can extend other classes.
- **Client ops**: changes made on a device that are waiting to be sent to the sync server, kept in their own small database.
- **DataScript**: an in-memory database that stores facts as *record, field, value* and answers Datalog queries.
- **Datalog**: a query language that finds data by describing patterns of facts, for example "blocks whose tag is Task and whose status is not Done".
- **DB graph**: a graph stored as a database. The model this code is built around.
- **DB worker**: the background part of Logseq that owns a graph's data and applies every change.
- **db-worker-node**: the DB worker running as a separate local server process, used by the desktop app and the CLI.
- **Durable Object**: a Cloudflare feature: a small server object with its own storage that handles one request at a time. Logseq uses one per synced graph.
- **E2EE**: end-to-end encryption: data is encrypted on your device, so the server cannot read it.
- **Electron**: a framework for building desktop apps with web technology.
- **Entity**: one record in the database, such as a block, page, tag or property, identified by a UUID.
- **File graph**: the older model, where each page is a Markdown file. Can be imported into a DB graph.
- **Graph**: one collection of notes; one notebook.
- **Journal**: a page created automatically for each day.
- **Markdown mirror**: an optional, readable Markdown copy of a DB graph, written by the worker.
- **MCP**: Model Context Protocol: a standard way for AI assistants to use tools and data sources.
- **Migration**: code that upgrades stored data when the schema changes.
- **OPFS**: Origin Private File System: private file storage that browsers give each website or web app.
- **Outliner operation**: a meaningful change request, such as `:save-block` or `:move-blocks`. All changes are made through these.
- **Property**: a named, typed field on a block, such as status or deadline.
- **Rebase**: re-applying your own unsent changes on top of changes from other devices you had not seen yet.
- **Render delta**: the compact list of what changed, which the worker sends to the UI after each change.
- **Schema**: the list of fields the database knows about and their types.
- ***t***: the sync server's change counter for a graph. Every accepted batch of changes moves it up by one.
- **Thread API**: the set of named requests the UI can send to the worker, each declared with `def-thread-api`.
- **Transaction**: a group of changes that are applied all together or not at all.
- **UUID**: a long, random, permanent id given to every block, so links keep working when text changes.
- **Web Worker**: a background thread a browser provides, so heavy work does not freeze the page.

### Acronyms and short names

Every acronym on this page, plus the short names you will meet in folder, file and function names.

| Acronym | Stands for | What it means here |
|---|---|---|
| ADR | Architecture Decision Record | A short document recording one design decision and why; Logseq's are in `docs/adr/`. |
| AES | Advanced Encryption Standard | The cipher that encrypts a graph's content when end-to-end encryption is on. |
| AI | Artificial intelligence | Here: AI assistants that read or change a graph through MCP or an API. |
| API | Application programming interface | Calls one program offers another: the plugin API, the desktop local API and the sync server's web API. |
| AWS | Amazon Web Services | Amazon's cloud; Logseq uses its Cognito sign-in service through the AWS Amplify library. |
| CLI | Command-line interface | The `logseq` command, built from `cli/`. |
| CLJS | ClojureScript | The main language; files end in `.cljs`, or `.cljc` when shared with Clojure. |
| CSS | Cascading Style Sheets | The styling language of web pages; Logseq writes most of it with Tailwind. |
| D1, R2 | Product names, not abbreviations | Cloudflare's hosted SQLite database (D1) and file storage (R2). |
| DO | Durable Object | A Cloudflare server object with its own storage; one per synced graph (`SyncDO`). |
| E2EE | End-to-end encryption | Data is encrypted on your device, so the server can't read it. |
| EDN | Extensible Data Notation | Clojure's text format for data, used for config (`deps.edn`, `shadow-cljs.edn`) and the translations in `src/resources/dicts/`. |
| FSRS | Free Spaced Repetition Scheduler | The algorithm that schedules flashcard reviews. |
| FTS5 | Full-Text Search, version 5 | SQLite's full-text index; the search database uses it with trigram matching. |
| HSX | A library name | The ClojureScript library for writing React components; it replaced Rum. |
| HTML, HTTP, HTTPS | HyperText Markup Language; HyperText Transfer Protocol (Secure) | The language of web pages, and the protocol for web requests; HTTPS is the encrypted form. |
| i18n | Internationalization (18 letters between i and n) | Making the UI translatable; texts live in `src/resources/dicts/`. |
| IPC | Inter-process communication | Messages between Electron's main process and a window. |
| JSON | JavaScript Object Notation | The common text format for data; sync messages are JSON. |
| JWT, JWKS | JSON Web Token; JSON Web Key Set | The signed sign-in token from Cognito, and the published keys that check its signature. |
| kvs | Key-value store | The single SQLite table where DataScript keeps its data, on devices and in each Durable Object. |
| ldb | `logseq.db` | The usual short alias for the `logseq.db` namespace in code. |
| MCP | Model Context Protocol | A standard way for AI assistants to use tools; the desktop app and the sync server both offer it. |
| OAuth | Open Authorization | The standard flow used to refresh Cognito sign-in tokens. |
| OPFS | Origin Private File System | The browser's private disk for one site; the worker keeps the SQLite files there. |
| PAT | Personal access token | A long-lived token a person creates so scripts can use the sync server's API. |
| PDF | Portable Document Format | Documents you can attach and annotate. |
| REST | Representational State Transfer | The style of the sync server's web API under `/api/v1`. |
| RSA | Rivest–Shamir–Adleman | A public-key cipher; each user has an RSA key pair used with encrypted graphs. |
| RTC | Real-time collaboration | An older name for sync that survives in some names, such as `src/main/frontend/handler/events/rtc.cljs`. |
| SAH | Sync access handle | The fast OPFS file handle behind sqlite-wasm's "opfs-sahpool" storage. |
| SCI | Small Clojure Interpreter | Runs small pieces of user-written code in queries and macros. |
| SDK | Software development kit | The plugin SDK, `@logseq/libs`, in `libs/`. |
| shui | A library name | Logseq's shared UI component library, in `deps/shui/`. |
| SQL | Structured Query Language | SQLite's query language; Logseq uses it for search and sync bookkeeping, not for notes. |
| SSE | Server-sent events | A one-way stream of events over HTTP; the desktop worker process pushes changes to the UI and the CLI with it. |
| tx | Transaction | A group of changes applied together; also the prefix of sync messages such as `tx/batch`. |
| UI | User interface | Everything you see and click. |
| URL | Uniform Resource Locator | A web address. |
| UUID | Universally unique identifier | The permanent id of every block and page. |
| VFS | Virtual file system | SQLite's storage layer; the browser uses the OPFS SAH pool VFS. |
| WAL | Write-ahead log | SQLite writes changes to a log first; the worker folds it back into the database when idle. |
| WASM | WebAssembly | Compiled code that browsers run fast; how SQLite runs in the browser. |

## 15. Further reading

- `docs/agent-guide/implemented/architecture/2026-08-24-logseq-runtime-and-engineering-guide.md`: the detailed engineering guide to runtimes, the worker daemon, sync, rendering, search and Graph View. Read this next if you are a developer.
- `docs/adr/`: architecture decision records: why sync, undo, encryption and rebase work the way they do.
- `docs/develop-logseq.md` and `docs/dev-practices.md`: setting up a development environment and the team's coding practices.
- `docs/cli/logseq-cli.md`: the command-line reference.
- `AGENTS.md`: repository rules for contributors, including tests and commit style.
- `CODEBASE_OVERVIEW.md`: an older, shorter overview. Parts of it describe earlier designs; for example, it mentions Rum, while the UI components now use React through HSX.
- The README of each library in `deps/`.
