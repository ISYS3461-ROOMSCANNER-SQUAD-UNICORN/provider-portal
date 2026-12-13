# Module report: Provider Portal UI mocks

Ticket #131 · branch `131-ui-mocks` · 14 Dec 2026

## What it does

The mocks are clickable web pages that look like the Provider Portal. Anyone can open them in a browser, click the menu and buttons, and see what each screen will do before the real app is built. Each page has a small dashed bar for switching to its loading, empty or error version.

## Why it exists

The team needs to agree on the screens before building the React app, while changes are still cheap. The mocks also set the visual rules once (colors, sizes, buttons) so the real app can reuse them.

## How it works

1. Open `frontend/src/shared/mocks/index.html`. It lists every screen.
2. Each page loads `_design/mock.css`, which loads `_design/tokens.css`. The tokens file holds colors and sizes. The CSS file holds the components.
3. `_design/mock.js` runs on every page. It draws the sidebar from the page's `data-active` value, builds the "Show state" bar from `data-states`, opens dialogs on click, and shows the toast after its delay.
4. Icons come from the Lucide icon library, loaded from the internet.

The design rules are in [docs/design/design-guidelines.md](../../design/design-guidelines.md).

## Diagrams

Component view (source: [c4-component.mmd](./c4-component.mmd)):

```mermaid
C4Component
  title Provider Portal UI mocks (ticket #131)

  Container_Boundary(mocks, "frontend/src/shared/mocks") {
    Component(index, "index.html", "HTML", "Front page that links to every screen")
    Component(pages, "Page groups", "HTML", "One folder per slice: S1-Accounts, S2-Property, S3-Ratings, S4-Booking, S5-Payments, Shared")
    Component(tokens, "tokens.css", "CSS", "Colors, type, spacing, radius, motion")
    Component(mockcss, "mock.css", "CSS", "Buttons, tables, forms, tags, dialogs, layout")
    Component(mockjs, "mock.js", "JavaScript", "Sidebar, state switcher, dialog openers, toast")
  }

  System_Ext(lucide, "Lucide icons CDN", "unpkg.com, pinned to 0.469.0")
  Component(guidelines, "design-guidelines.md", "Markdown", "Design rules: docs/design/design-guidelines.md")

  Rel(index, pages, "Links to")
  Rel(pages, mockcss, "Loads")
  Rel(mockcss, tokens, "Imports")
  Rel(pages, mockjs, "Loads")
  Rel(pages, lucide, "Loads icons from")
  Rel(mockjs, pages, "Draws sidebar and state bar in")
  Rel(guidelines, tokens, "Points to as source of truth")
  Rel(guidelines, mockcss, "Points to as component rules")
```

Page load and state switching (source: [code-sequence.mmd](./code-sequence.mmd)):

```mermaid
sequenceDiagram
    autonumber
    actor U as Receptionist
    participant B as Browser
    participant P as Page (e.g. bookings.html)
    participant C as mock.css
    participant T as tokens.css
    participant J as mock.js
    participant L as Lucide CDN

    B->>P: Open page (optionally ?state=empty)
    P->>C: Load stylesheet
    C->>T: @import tokens.css
    T-->>C: Colors, sizes, spacing
    P->>L: Load icon script
    P->>J: Load script at end of page
    J->>P: Fill aside.side from data-active (sidebar)
    J->>P: Build state bar from data-states, read ?state=
    J->>P: Show elements whose data-state matches
    J->>L: lucide.createIcons()
    L-->>P: Replace i[data-lucide] with SVG icons
    U->>J: Click a state button
    J->>P: Hide other states, show matching data-state elements
    U->>J: Click data-open button
    J->>P: showModal() on the named dialog
```

## Key files

All paths are under `frontend/src/shared/mocks/` unless shown otherwise.

- `index.html`: front page listing every screen
- `README.md`: how to view the mocks, and the screen checklist
- `_design/tokens.css`: colors, type, spacing, radius, motion (meant for the real app)
- `_design/mock.css`: shared components (buttons, tables, forms, tags, dialogs)
- `_design/mock.js`: mock-only helpers (sidebar, state bar, dialogs, toast)
- `S1-Accounts/`: register, activate, log in, Google details, profile, subscription, payment return
- `S2-Property/`: branches, branch form, rooms, room form, discounts, discount form
- `S3-Ratings/ratings.html`: rating statistics and comments
- `S4-Booking/`: booking list, booking details
- `S5-Payments/`: cancel booking, refund status
- `Shared/`: layout, 404 page, loading and error states
- `*/functional_actions_flows.md`: every receptionist action per slice, with requirement IDs, URL paths and click steps
- `docs/design/design-guidelines.md`: the design rules

## Gotchas and decisions

- **Static HTML, not React.** The pages open with no build step. The real app replaces `mock.js` and the page markup.
- **`tokens.css` is meant for the real app too.** Don't add colors to a page. Use the tokens, and keep the class names from `mock.css` in React components.
- **Icons need the internet.** Offline, the pages still work but the icons are missing.
- **The live booking toast is a nice-to-have.** Live updates were stretch goal S09, dropped on 4 Dec. The toast on `S4-Booking/bookings.html` shows the idea only.
- **Lam's two mocks were moved and restyled.** `subscription.html` now lives in `S1-Accounts/` and `ratings.html` in `S3-Ratings/`. The content is his. The rating options were regrouped into 1–2, 3 and 4–5 star groups to match PP-RATING-M01.
- **Icons are created once, at load.** Switching states only shows and hides elements.
- **Dark mode:** colors are defined in `tokens.css` and spot-checked on a few pages. Test it fully when the real screens are built.
- **The state bar is mock-only.** It won't exist in the real app.

## How to test it

1. From the repo root, start a local server:
   ```bash
   python3 -m http.server 5180 --directory frontend/src/shared/mocks
   ```
2. Open http://localhost:5180 and pick a screen.
3. Click through a flow using the sidebar and buttons. Compare with that folder's `functional_actions_flows.md`.
4. Use the dashed **Show state** bar, or add `?state=empty` (or `loading`, `error`) to the address.
5. Switch your system to dark mode and reload to check dark colors.
6. Make the window narrower than 900 px to check the phone layout.
