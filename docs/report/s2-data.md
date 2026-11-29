Data model explanation: tables for Rooms, Branches, Discounts

## country

This table is a list of countries containing the fields:
- `code`: abbreviated country code
- `name`: full country name
- `dial_code`: phone number prefix of the country
- `is_service_country`: true if country is one of the chosen countries for service

This table exists due to country of residence being a selectable list requirement for provider account registration (PP-REG-S04). It links to the `provider_account` table for that purpose. It also links to `city` table to specify what country each city is in.

**Supporting features:**
- Provider Account Registration (SRS 2.1)

**Design choices:**
- ***Separate country code and name.*** The country `code` serves as a short value for other tables to reference. Country `name` field is separate as mentioned in PP-REG-S04.
- ***Rejected: an enum in code.*** Residence needs every country; an enum of 250 values is worse than a table.

## city

This table is a list of cities containing the fields:
- `id`: Unique ID number for each city entry
- `country_code`: Shortened code of the country the city is in, references the country table.
- `name`: Full name of the city
- `time_zone`: The time zone the city is in, e.g. America/New_York

This table's main purpose is being the city list that properties (branches) are located in (PP-ROOM-S01), supporting search functionalities (PP-SEARCH-S01) and event city-specific provider request from CP (PP-EVENT-S02). It links to the `branch` table for this purpose. It links to the `country` table to specify the country of the city.

Supporting features:
- Room resources, images and classification (SRS 2.4)

## branch

This table is a list of branches (properties) of the providers, containing the fields:
- id: ID of branch
- provider_id: ID of branch's provider
- city_id: ID of city the branch is in
- name: Specific branch name to distinguish from others under the same provider
- created_at: time branch info is added, for auditing

This table exists to hold the list of branches (properties) that providers add to the system (PP-ROOM-S01), thus it links to the `provider_account` table. It links to `city` table to specify the city the branch is in, make it easier for filter by city (PP-SEARCH-01). It links to `room_listing` and `archived_room_listing` to specify the branch each room listing is located.

Supporting features:
- Room resources, images and classification (SRS 2.4)

Design choices:
- **No `country` field**: Since each `city` entry already references the `country_code` it is in, `branch` does not need to store this.

Enforced database rules:
- A branch can only be in a seeded city - Link to `city` with 1 `city_id` field

## room_listing

One short paragraph per table: what it holds, why it exists, which tables it links to (M1-D01)

This table is a list of room_listings of the branches for booking, containing the fields:

- `id`: ID of the listings
- `branch_id`: ID of the branches the listings are linked to
- `name`: A listing name to show to customer
- `bed_type`: type of bed in a listing (BUNK, SINGLE_TWIN, DOUBLE)
- `quantity`: Number of identical rooms of the same listing type
- `price_per_night`: Price to book a room in a listing per night
- `currency`: always 'USD' as agreed
- `description`: Optional description that providers can add to the listing
- `search_text`: Text containing keywords for full text search from CP (pending)
- `created_at`: time listing info is added, for auditing
- `updated_at`: time listing info is updated, for auditing

This table exists for providers to manage their room listings in each of their property branch, satisfying the room resources requirement (PP-ROOM-S02, PP-ROOM-S03), so it links to `branch` 

Supporting features:
- Room resources, images and classification (SRS 2.4)
- Room search services for Accommodation Provider and
Customer Portal (SRS 2.5)


Design choices:
- **Available quantity not stored:** It depends on the dates asked for, so it is calculated. A stored number would be wrong for every other date range.
- ***Discount:*** Lives in `room_discount`, separated by concerns so that is owned by Discount module.
- ***Rejected:*** 1 row per physical room, not required, redundant for identical rooms that is current just the `quantity` field.

**What happens to a deleted room listing:** Deleted room listings are moved to the `archived_room_listing` table to be excluded from searches while also for log keeping. (PP-ROOM-S04)

## room image

One short paragraph per table: what it holds, why it exists, which tables it links to (M1-D01)

For each table: which features use it, with the SRS section number (M1-P01)

For each table: one choice we made and the option we rejected ("why" question practice)

The rules the database enforces for these tables (rationale section 7)

## amenity

One short paragraph per table: what it holds, why it exists, which tables it links to (M1-D01)

For each table: which features use it, with the SRS section number (M1-P01)

For each table: one choice we made and the option we rejected ("why" question practice)

The rules the database enforces for these tables (rationale section 7)

## room_amenity

One short paragraph per table: what it holds, why it exists, which tables it links to (M1-D01)

For each table: which features use it, with the SRS section number (M1-P01)

For each table: one choice we made and the option we rejected ("why" question practice)

The rules the database enforces for these tables (rationale section 7)

## archived_room_listing

One short paragraph per table: what it holds, why it exists, which tables it links to (M1-D01)

For each table: which features use it, with the SRS section number (M1-P01)

For each table: one choice we made and the option we rejected ("why" question practice)

The rules the database enforces for these tables (rationale section 7)

## discount_package

One short paragraph per table: what it holds, why it exists, which tables it links to (M1-D01)

For each table: which features use it, with the SRS section number (M1-P01)

For each table: one choice we made and the option we rejected ("why" question practice)

The rules the database enforces for these tables (rationale section 7)

## room_discount

One short paragraph per table: what it holds, why it exists, which tables it links to (M1-D01)

For each table: which features use it, with the SRS section number (M1-P01)

For each table: one choice we made and the option we rejected ("why" question practice)

The rules the database enforces for these tables (rationale section 7)

Why room_discount belongs to Discount and is not a column on the room (rationale section 3, PP-DISCOUNT-S01)




