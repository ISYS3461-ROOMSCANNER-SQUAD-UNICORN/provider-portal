# Coding Conventions

How we name things and shape code, so every slice looks the same and reviews are quick.
Each rule follows what is already on `main`. When this page and the code disagree, copy the code and fix this page.

How to run things: [development.md](development.md). How we work with tickets and pull requests: [team-workflow.md](team-workflow.md). How screens look: [design/design-guidelines.md](design/design-guidelines.md).

---

## 1. Naming

### Backend (Java)

| Thing | Rule | Example |
|---|---|---|
| Module package | One lowercase word, one per business area | `com.roomscanner.provider.property` |
| What other modules may use | Interface ending in `Api`, in the module's root package | `PropertyApi` |
| Its implementation | `Default` + module + `Service`, in `internal/service` | `DefaultPropertyService` |
| Controller | Thing + `Controller`, in `internal/controller` | `CountryController` |
| Table class (entity) | Singular noun, in `internal/domain` | `Country` |
| Repository | Entity + `Repository`, in `internal/repository` | `CountryRepository` |
| Data passed between modules or returned to the screen | `record`. `Summary` for lists, `Details` for one item, `Request` for what comes in | `CountrySummary`, `RoomDetails`, `CreateRoomRequest` |
| Error | What went wrong + `Exception` | `RoomNotAvailableException` |
| Constants | `UPPER_SNAKE_CASE` | `HOLD_MINUTES = 15` |
| Methods | Verb first, plain English | `findRoom`, `createBranch`, `cancelBooking` |
| Test class | Class under test + `Tests` | `BookingShardRouterTests` |
| Test method | Says the rule being checked | `locksAccountAfterFiveWrongPasswords` |

### Database

| Thing | Rule | Example |
|---|---|---|
| Table | Singular, `snake_case` | `room_listing`, `price_quote` |
| Column | `snake_case` | `price_per_night` |
| Link to another row | Table name + `_id` | `branch_id` |
| Point in time | Ends in `_at`, type `TIMESTAMPTZ` | `expires_at`, `created_at` |
| Money | Whole cents, `INTEGER`, plus a `currency` column | `total`, `currency` |
| Yes/no | Reads as a statement | `flagged`, `provider_bookable` |
| Fixed choices | `TEXT` with a `CHECK`, values in `UPPER_SNAKE_CASE` | `status IN ('PENDING', 'CONFIRMED', 'CANCELLED')` |
| Index | `table_columns_idx` | `branch_provider_idx` |
| Rule (constraint) | `table_what_it_checks` | `provider_account_email_lowercase` |
| Migration file | `V<next number>__<verb>_<what>.sql` | `V7__create_room_listings.sql` |

### API

| Thing | Rule | Example |
|---|---|---|
| Our website's calls | Start with `/api/v1/` | `/api/v1/branches` |
| CP's calls | Start with `/partner/v1/`, exactly as the contract says | `/partner/v1/bookings/quote` |
| Path | Plural nouns, `kebab-case`, IDs in the path | `/api/v1/branches/{branchId}/rooms` |
| JSON fields | `camelCase` (contract §3.2) | `checkIn`, `roomQuantity` |
| Dates | `YYYY-MM-DD`. Timestamps ISO 8601 in UTC | `2026-12-20`, `2026-12-18T10:00:00Z` |
| Error codes | `UPPER_SNAKE_CASE`, from the contract's list (§3.5) | `VALIDATION_FAILED` |

### Frontend (React)

| Thing | Rule | Example |
|---|---|---|
| Feature folder | Lowercase, matches the sidebar | `features/property` |
| Page | `PascalCase` + `Page.jsx`, in `pages/` | `PropertyPage.jsx` |
| Other components | `PascalCase.jsx`, in `components/` | `BranchForm.jsx` |
| Hook | `use` + what it gives, in `hooks/` | `useBranches.js` |
| API calls | Verb + noun functions, in `api/` | `getServiceCountries`, `createBranch` |
| CSS classes | The class names from the mocks in `src/shared/mocks/_design/` | `card`, `tag`, `btn` |

### Everything else

| Thing | Rule | Example |
|---|---|---|
| Branch | Ticket number + short name | `140-search-rooms` |
| Commit | Short, plain, lowercase, says what changed | `add room search endpoint` |
| Redis key | `kind:{id}` | `lockout:{accountId}`, `rating-stats:{providerId}` |
| Settings in `application.yaml` | `kebab-case` | `booking.hold-minutes` |
| Environment variable | `UPPER_SNAKE_CASE` | `MAIN_DB_PORT` |

---

## 2. Backend patterns

### One request, one path

Every request goes the same way. The Property module is the working example.

```text
Controller -> module Api (interface) -> DefaultXService -> Repository -> database
```

- **Controllers stay thin.** They read the request, check its shape, call the `Api` and return the result. No business rules and no database access. A test fails the build if a controller uses a repository or entity directly.
- **Rules live in the service.** So does saving: everything one request changes is saved together, or not at all.
  - **Main database:** put `@Transactional` on the service, not the controller.
  - **Booking databases:** don't use `@Transactional`. It only covers the main database, so a failed booking could be left half saved. Pick the country with `BookingShardRouter`, then use `BookingDatabase.write(...)` to save and `BookingDatabase.read(...)` to read.
- **Other modules only use your `Api` and its records.** Never your entities, repositories or tables. Each `package-info.java` lists the modules you may use, and the build checks it.
- **Never return an entity.** Turn it into a record first.

### Small habits

- **Constructor injection.** Mark fields `private final`. Don't put `@Autowired` on fields.
- **Keep classes package-private** (no `public`) unless another package needs them.
- **Check input at the door.** Use `@Valid` on request records, with rules like `@NotBlank` and `@Positive` on the fields.
- **Errors:** throw a named exception from the service. One shared handler turns every exception into the contract's error reply (`code`, `message`, `correlationId`, `details`). Don't build error JSON in controllers.
- **Money:** whole cents (`int` or `long`) everywhere inside PP. Turn it into the contract's `Money` shape only when replying.
- **Time:** use `Instant` for moments and `LocalDate` for check-in and check-out. The database stores `TIMESTAMPTZ`, always in UTC.
- **IDs:** use `UUID` for the IDs PP creates, with these exceptions, which are all text:
  - Bookings, quotes and return payouts: a UUID that starts with `US-` or `CA-`, so we know which database holds it.
  - Countries: the country code, such as `US` or `CA`.
  - IDs from CP or PayPal: keep them exactly as they were sent. Never turn them into a `UUID`.
- **Never log** passwords, tokens, PayPal keys or activation links.
- **Comments say why,** not what. `// 15-minute hold, contract §5.3a` helps; `// set the time` doesn't.

### Databases and migrations

- **Only touch your own tables.** To read another module's data, call its `Api`. No links (foreign keys) across modules or databases.
- **Never edit a migration that has been merged.** Add a new one.
- **Before you merge, check the next free version number in your folder.** `db/migration/main` and `db/migration/booking` are numbered separately, so a main `V2` and a booking `V2` are fine. Two files with the same number in the same folder break the app for everyone.
- **A booking migration runs on both the USA and Canada databases.** Write it once in `db/migration/booking`.
- **Put the hard rules in the database too** (`NOT NULL`, `CHECK`, `UNIQUE`). The service still checks them first, so the user gets a clear message.

### Tests

- Write one test for each rule in your ticket's checklist.
- Tests run against real databases and Redis in throwaway containers, so don't fake the database.
- Test what the code does, not how it does it, so tests survive a rewrite.

---

## 3. Frontend patterns

### Folder layout for a feature

```text
features/property/
  index.js          what other parts may import
  pages/            one file per route
  components/       pieces used by those pages
  hooks/            loading and saving data
  api/              calls to the backend
```

- **Other features import only from `index.js`,** never from inside another feature's folders.
- **Every backend call goes through `request()`** in `shared/api/client.js`. Don't call `fetch` directly.
- **Data flows page -> hook -> api.** Pages don't call the API themselves.
- **Every screen handles 4 states:** loading, empty, error and normal, the same as the mocks' state switcher.
- **Pull shared pieces into `shared/components`** once two features need the same thing. Not before.

### Look and behaviour

- Copy the layout and class names from the matching mock in `src/shared/mocks/`.
- Every input has a label. Every icon-only button has an `aria-label`.
- Keep the login token in memory only. Never put it in `localStorage` or `sessionStorage`.
- Use the wording from the mocks. No technical words on screen.

---

## 4. Before you ask for review

- [ ] Names follow section 1
- [ ] Each request goes controller -> Api -> service -> repository
- [ ] Only your own tables, and a migration number that is free in its folder
- [ ] One test for each checklist rule
- [ ] Screens handle loading, empty, error and normal
- [ ] No passwords, keys or tokens in code or logs
