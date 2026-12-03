# S2 Data model: Rooms, Branches, Discounts
Data model explanation: tables for Rooms, Branches, Discounts

## 1. Module: Property
The tables in this section are managed by the backend `Property` module

### country
---

This table is a list of countries containing the fields:
- `code`: abbreviated country code
- `name`: full country name
- `dial_code`: phone number prefix of the country
- `is_service_country`: true if country is one of the chosen countries for service

This table exists due to country of residence being a selectable list requirement for provider account registration (PP-REG-S04). It links to the tables: `provider_account`, `city`

****Supporting features:****
- Provider Account Registration (SRS 2.1)

****Design choices:****
- ***Separate country code and name.*** The country `code` serves as a short value for other tables to reference. Country `name` field is separate as mentioned in PP-REG-S04.
- ***Rejected: an enum in code.*** Residence needs every country; an enum of 250 values is worse than a table.

### city
---
This table is a list of cities containing the fields:
- `id`: Unique ID number for each city entry
- `country_code`: Shortened code of the country the city is in, references the country table.
- `name`: Full name of the city
- `time_zone`: The time zone the city is in, e.g. America/New_York

This table's main purpose is being the city list that properties (branches) are located in (PP-ROOM-S01), supporting search functionalities (PP-SEARCH-S01) and event city-specific provider request from CP (PP-EVENT-S02). It links to the tables: `branch`, `country`.

**Supporting features:**
- Room resources, images and classification (SRS 2.4)

**Design choices**
- ***Rejected:*** free text on the branch. Breaks search and event matching.

### branch
---
This table is a list of branches (properties) of the providers, containing the fields:
- id: ID of branch
- provider_id: ID of branch's provider
- address: Address of the branch
- city_id: ID of city the branch is in
- name: Specific branch name to distinguish from others under the same provider
- created_at: time branch info is added, for auditing

This table exists to hold the list of branches (properties) that providers add to the system (PP-ROOM-S01). It links to the tables: `provider_account`, `city`, `room_listing`, `archived_room_listing`, `booking`, `price_quote`.

**Supporting features:**
- Room resources, images and classification (SRS 2.4)

**Design choices:**
- **No `country` field**: Since each `city` entry already references the `country_code` it is in, `branch` does not need to store this.

**Enforced database rules:**
- A branch can only be in a seeded city - Link to `city` with 1 `city_id` field

### room_listing
---
This table is a list of room_listings of the branches for booking, containing the fields:

- `id`: ID of the listings
- `branch_id`: ID of the branches the listings are linked to
- `name`: A listing name to show to customer
- `bed_type`: type of bed in a listing (BUNK, SINGLE_TWIN, DOUBLE)
- `quantity`: Number of identical rooms of the same listing type
- `price_per_night`: Price to book a room in a listing per night
- `currency`: always 'USD' as agreed
- `description`: Optional description that providers can add to the listing
- `search_text`: Text containing keywords for full text search from CP
- `created_at`: time listing info is added, for auditing
- `updated_at`: time listing info is updated, for auditing

This table exists for providers to manage their room listings in each of their property branch, satisfying the room resources requirement (PP-ROOM-S02, PP-ROOM-S03). It links to the tables: `branch`, `room_image`, `room_amenity`, `room_discount`, `booking`, `price_quote`.

**Supporting features:**
- Room resources, images and classification (SRS 2.4)
- Room search services for Accommodation Provider and Customer Portal (SRS 2.5)

**Design choices:**
- **Available quantity not stored:** It depends on the dates asked for, so it is calculated. A stored number would be wrong for every other date range.
- ***Rejected:*** 1 row per physical room, not required, redundant for identical rooms that is current just the `quantity` field.
- ***What happens to a deleted room listing?*** 
Deleted room listings are moved to the `archived_room_listing` table to be excluded from searches while also as a snapshot for log keeping. (PP-ROOM-S04)

### room image
---
This table is a list of image paths to images for each room listing, containing the fields:
- `id`: ID of the image
- `room_id`: ID of the room listing the image captures
- `file_path`: The path/link to the image file
- `sort_order`: Order in which the image is organized

This table exists to allow providers to add multiple room images to their listings, satisfying the requirement (PP-ROOM-S05). It links to the tables: `room_listing`.

**Supporting features:**
- Room resources, images and classification (SRS 2.4)
- Room search services for Accommodation Provider and Customer Portal (SRS 2.5)

**Design choices:**
- ***Rejected***: Storing images in database. This bloats back-ups and slows queries. 

- ***Where image files live?***
They are stored in Cloudflare R2, the table only stores the path.

### amenity
---
This table is a list of fixed room amenities, containing the fields:
- `code`: the amenity codes, including FREE_WIFI, KITCHEN, WASHING_MACHINE, PETS_ALLOWED, PRIVATE_BATHROOM, AIR_CONDITIONING, DISABLED_FACILITIES
- `label`: PP's own text label for each code

This table exists to store the required amenities (PP-ROOM-S06). It links to the tables: `room_amenity`

**Supporting features:**
- Room resources, images and classification (SRS 2.4)
- Room search services for Accommodation Provider and Customer Portal (SRS 2.5)

**Design choices:**
- ***Table entry instead of enum:*** Since this list can expand, having a table is easier for making changes

### room_amenity
---
This table shows what amenities each room listing has, containing the fields:
- `room_id`: ID of a room listing
- `amenity_code`: Code of the amenity the room listing has

This table exists to represent the many-to-many relationship between `amenity` and `room_listing`. It links to the tables: `amenity`, `room_listing`.

**Supporting features:**
- Room resources, images and classification (SRS 2.4)
- Room search services for Accommodation Provider and Customer Portal (SRS 2.5)

**Enforced database rules:**
- A room cannot have the same amenity twice, or an unknown amenity - Compound primary key, linked to `amenity` and `room_listing`

### archived_room_listing
---
This table is a list of room listings that has been archived/deleted, containing the fields:
- `id`: ID of the archived listing
- `branch_id`: ID of branch the room listing is located in
- `name`: A listing name to show to customer
- `bed_type`: type of bed in a listing (BUNK, SINGLE_TWIN, DOUBLE)
- `quantity`: Number of identical rooms of the same listing type
- `price_per_night`: Price to book a room in a listing per night
- `currency`: always 'USD' as agreed
- `description`: Optional description that providers can add to the listing
- `amenities`: List of amenities in JSON form
- `images`: List of room images paths in JSON form
- `created_at`: time listing info is added, for auditing
- `archived_at`: time listing info is archived, for auditing

This table exists to store authorized deleted room listings as required in PP-ROOM-S04. It links to tables: `branch`.

**Supporting features:**
- Room resources, images and classification (SRS 2.4)

Design choice:
- ***Store amenities and images as JSON list:*** In order to preserve references together(PP-ROOM-S04) as static entries in 1 table instead of multiple.
- ***Rejected:*** Deleted tag, since this moves the entry from room_listing to here, the archived listing is already separate from the active ones.

## 2. Module: Discount
The tables in this section are managed by the backend `Discount` module

### discount_package
---
This table is the list of discount packages providers create for their applicable listings, containing the fields:
- `id`: ID of the discount package
- `provider_id`: ID of the provider account adding the package
- `name`: Display name for the discount
- `percent`: The discount percentage to apply to the listing price
- `status`: Status of the discount package, including ACTIVE, CANCELLED
- `cancelled_at`: timestamp the package is cancelled, for auditing
- `created_at`: timestamp the package is created, for auditing

This table exists to store the discount packages defined by the providers (PP-DISCOUNT-S01). It links to the tables: `provider_account`, `room_listing`, `price_quote`

**Supporting features:**
- Premium discount packages and room policy selection (SRS 2.8)

**Design choices:**
- ***Why cancel instead of delete?*** Old quotes and bookings name the package they used. The row must stay so they still make sense.

### room_discount
---
This table is the list of the IDs of discount packages and the room listings they apply to, containing the fields:
- `package_id`: ID of a discount package
- `room_id`: ID of the room listing the package is applied to
- `assigned_at`: Timestamp when the package is applied to the room listing

This table exists to represent the many-to-one relationship between `room_listing` and `discount_package` (PP-DISCOUNT-S01), the reason for its existence instead of a field in room_listing is explained in the design choices section below. It links to the tables: `room_listing`, `discount_package`.

**Supporting features:**
- Premium discount packages and room policy selection (SRS 2.8)

**Design choices:**
- ***Rejected***: Many packages per room. Then we would need a rule for combining them. PP-DISCOUNT-S01 says "which policy applies", singular.
- ***Why room_discount belongs to Discount and is not a column of room_listing?*** Lives in `room_discount`, separated by concerns so that it is used by just the Discount module.

**Enforced database rules:**
- A room listing has at most one discount package - `room_discount`'s primary key is the room listing ID
