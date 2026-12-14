# S2 Property and Discounts: actions and flows

| # | Receptionist action | Requirement | Page (mock file) | URL path |
|---|---|---|---|---|
| A1 | See all branches | PP-ROOM-S01 | `branches.html` | `/properties` |
| A2 | Add a branch | PP-ROOM-S01 | `branch-form.html` | `/properties/new` |
| A3 | Edit a branch | PP-ROOM-S01 | `branch-form.html?state=edit` | `/properties/:branchId/edit` |
| A4 | See the rooms of a branch | PP-ROOM-S03, PP-ROOM-S05 | `rooms.html` | `/properties/:branchId/rooms` |
| A5 | Add a room with photos, amenities and a discount | PP-ROOM-S02, PP-ROOM-S05, PP-ROOM-S06, PP-DISCOUNT-S01 | `room-form.html` | `/properties/:branchId/rooms/new` |
| A6 | Edit a room (details, photos, amenities, discount) | PP-ROOM-S03, PP-ROOM-S05, PP-ROOM-M01 | `room-form.html?state=edit` | `/properties/:branchId/rooms/:roomId/edit` |
| A7 | Archive a room | PP-ROOM-S04 | `rooms.html` (dialog) | `/properties/:branchId/rooms` |
| A8 | Archive a room that has upcoming bookings (blocked) | PP-ROOM-S04 | `rooms.html?state=blocked` | `/properties/:branchId/rooms` |
| A9 | See all discounts | PP-DISCOUNT-S01 | `discounts.html` | `/discounts` |
| A10 | Create a discount | PP-DISCOUNT-S01 | `discount-form.html` | `/discounts/new` |
| A11 | Edit a discount | PP-DISCOUNT-S01 | `discount-form.html?state=edit` | `/discounts/:discountId/edit` |
| A12 | Cancel a discount | PP-DISCOUNT-S01, PP-DISCOUNT-S02 | `discount-form.html?state=edit` (dialog) | `/discounts/:discountId/edit` |
| A13 | Choose a discount for a room | PP-DISCOUNT-S01 | `room-form.html?state=edit` | `/properties/:branchId/rooms/:roomId/edit` |

## A1. See all branches
**Start:** any page
1. Click **Properties** in the sidebar → the branch list loads (state Loading: grey bars).
2. Each row shows branch name, city and country, address, time zone and number of rooms.
**End:** `branches.html`, two branches: New York Midtown (USA) and Toronto Harbourfront (Canada).
**If it goes wrong:** "Couldn't load your branches." with **Try again** (state Error). A new account sees "No branches yet" with **Add branch** (state Empty).

## A2. Add a branch
**Start:** `branches.html`
1. Click **Add branch** → empty branch form (state New).
2. Type the branch name and street address.
3. Choose **Country**: only USA and Canada are offered.
4. Choose **City**: the list fills with that country's cities once a country is picked. The time zone appears under it (read-only, set from the city).
5. Click **Save branch** → button shows "Saving…" (state Saving).
**End:** back on `branches.html` with the new branch in the list.
**If it goes wrong:** missing name or city → red summary "2 fields need fixing. Nothing was saved." and a message under each field, e.g. "Enter a branch name so you can tell branches apart." (state Validation error). Server answers 400 `VALIDATION_FAILED`.

## A3. Edit a branch
**Start:** `branches.html`
1. Click the pencil next to a branch (or **Edit branch** on its rooms page) → form opens filled in (state Edit).
2. Change the name or street address. Country and city are locked once the branch has rooms (the country decides which booking database is used). To open in another city, add a new branch (A2).
3. Click **Save changes** → "Saving…" (state Saving).
**End:** back on `branches.html` with the updated details.
**If it goes wrong:** same field errors as A2 (state Validation error).

## A4. See the rooms of a branch
**Start:** `branches.html`
1. Click a branch row or **View rooms** → `rooms.html`, crumbs "Properties › Midtown".
2. Each room shows a photo thumbnail, name, type, guests, photo count, price per night, quantity, amenities and the discount applied (pink tag, or "None").
3. Click a discount tag → `discounts.html`.
**End:** room list for that branch. Archived rooms are not listed.
**If it goes wrong:** "Couldn't load rooms for this branch." with **Try again** (state Error). A branch with no rooms shows "No rooms in this branch" with **Add room** (state Empty).

## A5. Add a room with photos, amenities and a discount
**Start:** `rooms.html`
1. Click **Add room** → empty room form (state New).
2. Type room name, choose room type (Bunk, Single or twin, Double), enter price per night in USD, quantity (rooms of this kind), max adults and max children, and an optional description.
3. Drag photos onto the drop zone or click **Choose photos** → thumbnails appear with a spinner while each uploads; the save button shows "Uploading photos…" and can't be clicked yet (state Uploading photos). First photo is marked **Cover**.
4. Click amenity chips to turn them on (pink) or off: Free WiFi, Kitchen, Washing machine, Pets allowed, Private bathroom, Air conditioning, Disabled facilities.
5. Choose a **Discount package**, or leave **None**. The "Customers see" card shows the full price and the Premium price.
6. Click **Save room**.
**End:** "Deluxe King saved. Customers see the changes now." (state Saved), with a link back to rooms.
**If it goes wrong:** quantity 0 → "Quantity must be at least 1."; empty name → "Enter a room name. Customers see it in search." Summary "2 fields need fixing. Nothing was saved." (state Validation error, server 400 `VALIDATION_FAILED`). Nothing is saved.

## A6. Edit a room
**Start:** `rooms.html`
1. Click the room name or its pencil → form opens filled in (state Edit), with its 5 photos.
2. Change fields, click **Remove** under a photo to drop it, add photos (A5 step 3), turn amenities on or off.
3. Click **Save changes**.
**End:** "Deluxe King saved." (state Saved). Existing bookings keep their price.
**If it goes wrong:** field errors as in A5 (state Validation error).

## A7. Archive a room
**Start:** `rooms.html`
1. Click the archive icon on **Budget Bunk** → dialog "Archive Budget Bunk?" explains it leaves search, past bookings keep their details, and it can't be undone.
2. Click **Keep room** to back out, or **Archive room** (red) to go ahead.
**End:** green message "Budget Bunk archived. It no longer shows in search. Past bookings still show it." and the room is gone from the list (state Archived).
**If it goes wrong:** see A8.

## A8. Archive a room that has upcoming bookings (blocked)
**Start:** `rooms.html`
1. Click the archive icon on **Deluxe King** → same confirm dialog.
2. Click **Archive room** → server answers 409.
**End:** red message "Couldn't archive Deluxe King. This room has upcoming bookings. Cancel or finish them first." with **View bookings** (goes to `/bookings`). The room stays in the list (state Archive blocked).
**If it goes wrong:** this is the error case.

## A9. See all discounts
**Start:** any page
1. Click **Discounts** in the sidebar → `discounts.html`.
2. Each row shows name, percent off, who gets it (Premium customers), rooms using it, and status (Active or Cancelled, with the date it was cancelled).
**End:** discount list.
**If it goes wrong:** no discounts yet → "No discounts yet" with **New discount** (state Empty).

## A10. Create a discount
**Start:** `discounts.html`
1. Click **New discount** → empty form (state New).
2. Type a name and percent off (1 to 100). Description is optional. "Who gets it" is fixed to Premium customers.
3. Click **Create discount**.
**End:** back on `discounts.html` with the new discount, status Active. It is used once chosen on a room (A13).
**If it goes wrong:** "Enter a name for this discount." / "Enter a percent from 1 to 100." (state Validation error).

## A11. Edit a discount
**Start:** `discounts.html`
1. Click an active discount → form opens filled in (state Edit; the mock links only Winter Escape). The side card lists the rooms using it, with old and new Premium prices.
2. Change the name or description, click **Save changes**. The percent is shown but locked: "Can't be changed. For a different percent, cancel this discount and create a new one." (data model 4.12).
**End:** **Saving…** on the button (state Saving), then back on `discounts.html`. Changes apply to new bookings only.
**If it goes wrong:** field errors as in A10. Cancelled discounts can't be opened for editing.

## A12. Cancel a discount
**Start:** `discount-form.html?state=edit` (Winter Escape)
1. Next to the **Active** status, click **Cancel discount** → dialog "Cancel Winter Escape?" says 2 rooms use it, new bookings pay full price, and bookings already made keep their price (team's proposed rule for PP-DISCOUNT-S02, to confirm). It can't be undone.
2. Click **Keep discount** to back out, or **Cancel discount** (red).
**End:** `discounts.html` with "Winter Escape cancelled. Its 2 rooms now show full price. Bookings already made keep their price." The row shows Cancelled, Today, and no rooms (state Just cancelled).
**If it goes wrong:** a failed save keeps the discount Active; show the error alert pattern (not mocked separately).

## A13. Choose a discount for a room
**Start:** `rooms.html`
1. Click a room's pencil → `room-form.html?state=edit`.
2. In the **Discount** card, open **Discount package** and pick one active package, or **None**. Cancelled packages are not offered. A room has at most one.
3. The "Customers see" card updates the Premium price (e.g. $120.00 → $108.00).
4. Click **Save changes**.
**End:** "Deluxe King saved." On `rooms.html` the room shows the discount tag.
**If it goes wrong:** field errors as in A5. **Manage discounts** link opens `discounts.html` if the right package doesn't exist yet.
