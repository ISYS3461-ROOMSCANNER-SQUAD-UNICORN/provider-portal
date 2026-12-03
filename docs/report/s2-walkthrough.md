# S2 feature walkthrough
This walkthrough traces the 2 features below through across the following:
- [Property frontend component diagram](../diagrams/frontend-component-property.drawio.png)
- Simple representation of backend `Property` and `Discount` modules containing the layers: controller → service → repository → database
- [Entity-Relationship Diagram data model](../diagrams/entities-erd.drawio.png)
- [S2 data explanations](./s2-data.md)

## 1. Feature: Add a room listing
- Objective: Add room listing with amenities and a discount package
- Steps:
    1. User goes to the Property/Branch Detail component (PropertyDetail), which renders the Room Listing Form (RoomListingForm component). To populate selectable fields (e.g. amenities, discount packages, etc.), RoomListingForm uses useRoomListingForm hook, which calls roomListingService to retrieve: 
        - RoomListingForm → useRoomListingForm → roomListingService → Backend (`Property` & `Discount` modules)
    2. Backend gets list of selectable values from database (table `amenity`, `discount_package`) to return to frontend: 
        - `Property` & `Discount` controllers → services → repositories → database (tables `amenity`, `discount_package`)
    3. User fills the form, including uploading room photos, and clicks "Add". RoomListingForm uses useRoomListingForm hook to request a presigned URL for uploading photos: 
        - RoomListingForm → useRoomListingForm → roomListingService → Backend (`Property` module)
    4. Backend `Property` module generates Cloudflare R2 presigned URLs and corresponding image keys/paths to respond to the request: 
        - `Property` controller → service
    5. useRoomListingForm hook uploads photo files to Cloudflare R2 storage with presigned URLs: 
        - useRoomListingForm → Cloudflare R2 (REST upload via presigned URL)
    6. useRoomListingForm hook submits form input data and uploaded image keys/paths to the backend: 
        - useRoomListingForm → roomListingService → Backend (`Property` module)
    7. Backend `Property` module validates and saves new listing to `room_listing` table and relevant linked tables (`room_image`, `room_amenity`): 
        - `Property` controller → service → repository → database (tables `room_listing`, `room_image`, `room_amenity`)
    8. `Property` service then calls `Discount` module to save the assigned discount package - room listing record to `room_discount`: 
        - `Property` service → `Discount` public interface (in-process) → `Discount` service → repository → database (table `room_discount`)

**Note - Need to re-discuss with team:** Room listing photos uploads were originally thought to be from the frontend as PR [#101](https://github.com/ISYS3461-ROOMSCANNER-SQUAD-UNICORN/provider-portal/pull/101#pullrequestreview-6124818517) states that frontend diagram include "Cloudflare R2 as a grey box (images loaded by link)", so this is the current design. However, [A09](../entities-architecture.md) states "only the backend can upload or delete", so unsure on this how this would work. Also, image resizing is only required for provider avatar uploads (PP-PROFILE-M01), so room listing photos may not be necessary.

## 2. Feature: Delete room listing
- Objective: Delete (Archive) room listing
- Steps:
    1. Within the Property Detail component (PropertyDetail), the property's room listings are displayed as a list of Room Listing Card components (RoomListingCard). Each card provides a Delete action. User clicks *Delete* on a RoomListingCard, which triggers the useDeleteRoomListing hook to send a deletion request for that room listing ID through roomListingService: 
        - RoomListingCard → useDeleteRoomListing → roomListingService → Backend (`Property` module)
    2. Backend `Property` module receives the request, verifies that the room listing has no upcoming pending or confirmed bookings with the `Booking` module public interface (in-process): upcoming bookings for this room. 
        - `Property` controller → `Property` service → `Booking` module public interface
        - If pending or confirmed bookings exist, the operation is cancelled and a 409 Conflict response is returned to the frontend. 
        - If not, the `Property` service archives the room listing (next step)
            
    3. In one transaction, the `Property` module inserts a new row in `archived_room_listing` (same ID, with `amenities` and `images` as JSON snapshots), and deletes the original record from tables `room_listing`, `room_image`, `room_amenity`, and from `room_discount` through `Discount` module's interface:
        - <u>Insert new archived room listing</u>: `Property` service → repository → database (table `archived_room_listing`) 
        - <u>Deletes record from relevant tables of `Property` module</u>: `Property` service → repository → database (tables `room_listing`, `room_image`, `room_amenity`)
        - <u>Deletes record from relevant tables of `Discount` module</u>: `Property` service → `Discount` public interface (in-process) → `Discount` service → repository → database (table `room_discount`)

## 3. One thing that can go wrong

Receptionist submits an invalid input in the RoomListingForm (e.g. quantity = 0, missing name). Step 7 in feature 1 would invalidate these fields and send back error code 400 `VALIDATION_FAILED` along with invalid fields and message listed in `details[]`. RoomListingForm can show the message under the corresponding fields, nothing is saved to database.

