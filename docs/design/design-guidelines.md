# Provider Portal Design Guidelines

How the Provider Portal looks, moves and talks. Every screen, mock or real, follows this page.

- **Colors, sizes and spacing:** [`frontend/src/shared/mocks/_design/tokens.css`](../../frontend/src/shared/mocks/_design/tokens.css). This is the source of truth. The React app imports the same file.
- **Components (buttons, tags, tables, forms…):** [`frontend/src/shared/mocks/_design/mock.css`](../../frontend/src/shared/mocks/_design/mock.css). Keep these class names when building React components.
- **Every screen:** open [`frontend/src/shared/mocks/index.html`](../../frontend/src/shared/mocks/index.html) in a browser.

Who uses it: one receptionist, at a desk, most of the day. They check new bookings, approve or cancel them, and keep rooms and prices up to date.

**The look:** a Mac system app, like System Settings or Mail. A light frosted sidebar, large bold page titles, white rounded sections on a light gray window, thin separators inside sections, gray buttons, and one pink accent. No borders around sections, no dark bars, no heavy shadows.

## 1. Principles

Based on Apple's design principles (WWDC *Designing Fluid Interfaces* and *Principles of Great Design*), applied to this app.

| Principle | What it means here |
|---|---|
| **Calm by default** | Mostly white and light gray, like a Mac app. Color is used only when it means something. |
| **One loud color** | Pink marks what matters right now: the main button, where you are, what's new. Nothing else is pink. |
| **Respond instantly** | Buttons react the moment you press them, not when you let go. Never make the user wait without showing why. |
| **Say where you are** | Every screen answers: where am I, what can I do, how do I go back. The sidebar shows where you are, and the top bar shows the path. |
| **Forgive mistakes** | Ask before anything that moves money or can't be undone (cancel, archive). Don't ask for anything else. |
| **Simple, not empty** | Show the common task first. Put rare options one step deeper. Every element has to earn its place. |

## 2. Color

### Base (Apple system grays)
| Use | Light | Dark |
|---|---|---|
| Window background | `#F5F5F7` | `#000000` |
| Sections, dialogs | `#FFFFFF` | `#1C1C1E` |
| Input and hover fill | `#F2F2F7` | `#2C2C2E` |
| Gray button, segmented control track | gray at 12% | gray at 24% |
| Separators inside a section | `#E5E5EA` | `#38383A` |
| Input borders | `#D2D2D7` | `#48484A` |
| Main text | `#1D1D1F` | `#F5F5F7` |
| Secondary text, hints | `#6E6E73` | `#98989D` |
| Sidebar | light gray, frosted (72% + blur) | dark gray, frosted |

### Accent (pink)
| Token | Color | Use it for |
|---|---|---|
| `--accent` | `#FF2D78` | **Marks only:** the icon of the open sidebar section, the focus ring, the "live" dot. Never for text. |
| `--accent-fill` | `#E11D74` | The **one** main button on a screen, selected chips, the menu count badge. White text on it: 4.5 : 1. |
| `--accent-text` | `#BE185D` | Links and short accent words. 6.0 : 1 on white. |
| `--accent-tint` | `#FFF0F5` | A new row in a list. |

**Rules:**
- One pink button per screen, for the main action ("Approve booking", "Save room"). Every other button is gray or plain text.
- Never use pink for warnings or errors. Red is for those, and pink must never be confused with red.
- In dark mode the pink gets lighter (`#FF5C93`) so it stays readable.

### Booking status tags
Every status uses the same light gray tag with dark text and a **small colored dot** (Apple's system colors). The word always names the status, so color is never the only clue (people with color blindness can still read it).

| Status | Dot | Tag text |
|---|---|---|
| Waiting for approval | orange `#FF9500` | Waiting |
| Approved | green `#34C759` | Approved |
| Cancelled | red `#FF3B30` | Cancelled |
| Refunded | gray `#8E8E93` | Refunded |
| Past / completed | light gray `#C7C7CC` | Completed |

Refund status reuses the same tags: Pending = waiting dot, Sent = refunded dot, Failed = cancelled dot.

### Messages
Errors use red text on a pale red background, success uses green, warnings use amber. These appear only in messages (alerts, field errors), never as decoration.

### Contrast (checked)
Every text color passes the standard minimum of 4.5 : 1 for small text.

| Pair | Ratio |
|---|---|
| Main text on window | 15.5 |
| Secondary text on window | 4.7 |
| Secondary text on white | 5.1 |
| White on pink button | 4.5 |
| Link pink on white | 6.0 |
| Tag text on tag | 9.5 |
| Error text on error tint | 4.9 |
| Dark mode: pink on section | 5.8 |
| Dark mode: secondary on section | 5.9 |

## 3. Type

- **Font:** San Francisco (the system font on Apple devices), with Segoe UI or Roboto elsewhere. SF Pro Display for titles, SF Pro Text for everything else. Nothing to load.
- **Sizes:** 13 (tags, column labels) · 14 (second lines, help text) · 16 (body, list rows) · 20 (section titles and page intros) · 36 (page titles) · 40 (big numbers).
- **Letter spacing depends on size,** as Apple does it: titles −0.022em, body −0.01em, small labels 0. Never one value for all sizes.
- **Weight:** page titles bold (700), section titles semibold (600), labels medium (500), body regular (400).
- **Numbers line up:** money, dates and counts use tabular figures and are right-aligned in lists.
- **Capitals:** sentence case everywhere ("Save branch", not "Save Branch"). No ALL CAPS labels.

## 4. Spacing and layout

- **Spacing steps:** 4, 8, 12, 16, 20, 24, 32, 40, 48 px. Don't use anything in between.
- **Corners:** 10 px for buttons and inputs, 12 px for sections, 16 px for dialogs.
- **Room to breathe:** 32 px inside sections and between them, list rows about 64 px tall, detail rows 18 px top and bottom.
- **Page layout:**
  1. A floating frosted sidebar on the left: a rounded panel set 12 px in from the window edges. App icon and name at the top, then the menu in three groups with small gray headings (Front desk: Bookings, Ratings · Hotel: Properties, Discounts · Account: Profile, Subscription), then the hotel name and log out at the bottom. Menu items are 44 px tall; the open one is a soft gray pill with its icon in pink.
  2. A frosted top bar, 64 px tall, with only the page path (Bookings › US-1044). Content scrolls under it.
  3. A large bold page title, one line saying what the page is for, and the main action on the right.
  4. White rounded sections that fill the window. Side margins grow with the window (24 to 72 px); content stops at 1760 px on very large screens.
- **Narrow screens (under 900 px):** the sidebar becomes a frosted row across the top (log out stays as an icon), and two-column layouts stack into one.

## 5. Components

| Component | Rules |
|---|---|
| **Button** | 40 px high, 10 px corners, no border. Main = pink fill. Default = light gray fill. Plain = pink text only, for low-priority actions. Shrinks slightly when pressed. Labels say what happens: "Approve booking", "Cancel and refund $216.00". |
| **Destructive button** | Red fill, only inside a confirm dialog. Names the result ("Archive room"), never just "OK". |
| **Status tag** | See §2. 6 px corners, never candy-colored bubbles. |
| **Segmented control** | Gray track with the selected option raised in white (like the Mac). Shows counts ("Waiting 3"). Used for booking status filters. |
| **List** | Like Mail: no outer border, rows about 52 px tall, a bold first line and a gray second line, thin separators that stop short of the section edges. The whole row is clickable and the name is a real link (so keyboards work). New rows get the pink tint. |
| **Detail rows** | Gray label on the left, value right next to it (not pushed to the far edge, so wide screens stay easy to read), thin separator between rows. |
| **Form field** | Label above, help text below, error text below in red with an icon. 44 px high, 10 px corners, a light border. Required fields get a pink `*`. On focus, the border turns pink with a soft pink glow. Check fields as the user goes, not only on submit. |
| **Chips** | Multi-select options (amenities). Gray when off, pink fill with white text when on. |
| **Dialog** | Only to confirm money or deletion. Dims and slightly blurs the page behind it. Says exactly what will happen ("The guest gets $216.00 back to their PayPal email"). |
| **Toast** | Bottom right, frosted, short. Used for "new booking arrived" and "Saved". Hides by itself after 5 seconds. Has a link if there's somewhere to go. |
| **Empty state** | A rounded gray icon tile, a title naming what's missing, one line on how it fills up. Never just "No data". |
| **Loading** | Gray placeholder bars in the shape of the content, gently pulsing. Buttons show a small spinner while saving. |
| **Error** | Red message box: what happened, then what to do, plus a "Try again" button. Never show raw error codes alone. |

## 6. Motion

From Apple's fluid interface rules, kept small for a work tool:
- **Instant feedback:** buttons react on press (scale to 97%, 120 ms).
- **Short and smooth:** dialogs and toasts fade and grow in 240 ms with an ease-out curve. Nothing over 300 ms.
- **Enter and leave the same way:** a dialog that grows in shrinks back out.
- **Never block input:** the user can click or close while something is still animating.
- **No bouncing,** except later for real drag gestures (if added).
- **Only animate position and fade** (transform and opacity). They stay smooth on slow laptops.
- **Reduced motion:** if the user's system asks for less motion, animations turn off and changes happen instantly.

## 7. Frosted surfaces

Three things are see-through and blurred, the way macOS does it: the **sidebar**, the **top bar** and the **toast**. Content scrolls under the top bar and shows through, which tells the user there's more above. Everything else is solid, so lists stay easy to read.
- If the user's system asks for less transparency, all three become solid.
- Never put a see-through surface on top of another one.

## 8. Accessibility checklist

- [ ] Text contrast is at least 4.5 : 1 (see §2).
- [ ] Color is never the only clue. Status tags always have the word.
- [ ] Every input has a visible label.
- [ ] Icon-only buttons have a hidden label (`aria-label`).
- [ ] The pink focus ring shows on every control when using the keyboard.
- [ ] The tab order matches the visual order.
- [ ] Loading areas are marked busy (`aria-busy`). Alerts are announced (`role="alert"`).
- [ ] The layout works at 375, 768, 1024 and 1440 px wide.
- [ ] Reduced motion, reduced transparency and high contrast settings are respected.

## 9. Wording

- Plain and short. Talk like a helpful colleague.
- Sentence case. No "please", no "successfully", no exclamation marks.
- Buttons are verbs: "Add room", "Approve booking".
- Errors say what happened, then what to do: "Couldn't load bookings. Check your connection and try again."
- Money always has the currency and two decimals: "$216.00".
- Dates are short and clear: "15–17 Dec", plus nights ("2 nights").

## 10. Using this in React

1. Import `tokens.css` once in `main.jsx`.
2. Build components with the same names as `mock.css` (Button, Tag, Tabs, Table, Field, Dialog, Toast, EmptyState).
3. Use the tokens (`var(--accent-fill)`), never hex values.
4. Icons come from Lucide (`lucide-react`), the same set as the mocks. No emoji.

## Open questions

- Does the Customer Portal team use a brand color? If so, check it doesn't clash with our pink.
- Dark mode is defined and spot-checked on a few mocks. Test it properly when the real screens are built.
