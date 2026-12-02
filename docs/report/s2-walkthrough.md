# S2 feature walkthrough

## 1. Feature: Add a room listing
- Objective: Add room listing with amenities and a discount package
- Steps:
    1. User goes to a Property/Branch detail component (PropertyDetail) which renders a Room Listing form (RoomListingForm)
    2. The listing form component uses useRoomListingForm hook to tell roomListingService to request selectable values (amenities, discount packages) from the backend for selectable input fields: RoomListingForm → useRoomListingForm → roomListingService. 
    3. Backend (`Property` & `Discount` modules) gets list of selectable values from database (table `amenity` & `discount_package`) to return to frontend: `Property` & `Discount` controller → service → repository → database
    4. User fill the form with details about the listing, including photos, and click "Add". RoomListingForm uses useRoomListingForm hook to tell roomListingService to request a presigned URL for uploading photos: RoomListingForm → useRoomListingForm → roomListingService. 
    5. Backend `Property` module generate the URL for Cloudflare R2, along with the image keys/paths for each photo to respond: `Property` controller → service
    6. Hook useRoomListingForm uploads photo files to Cloudflare R2 storage with presigned URL: useRoomListingForm → (REST upload - Presign URL) → Cloudflare R2 
    7. Hook useRoomListingForm sends form input values and uploaded image keys/paths to the backend: useRoomListingForm → roomListingService. 
    8. Backend Propety module saves new listing to `room_listing` table and relevant linked tables (`room_image`, `room_amenity`): Property controller → service → repository → database. `Property` service then calls `Discount` module to save the assigned discount package - room listing record to `room_discount`: `Property` service → `Discount` controller → service → repository → database.

## 2. Feature: Delete room listing
- Objective: Delete (Archive) room listing
- Steps:
    1. Also in a property details component (PropertyDetail), the list of the branch's room listings contains each listing in its own RoomListingCard component, each also contains a "delete" option
    2. User clicks "delete" on a RoomListingCard, which triggers the deletion event of the useDeleteRoomListing hook and sends a deletion request for that room listing ID to the backend through the frontend roomListingService: RoomListingCard → useDeleteRoomListing → roomListingService
    3. Backend `Property` module receives the deletion request, checks if there are active bookings under that listing ID with the `Booking` module using a REST request. If yes, then cancel the operation and sends an error 409 response for frontend to display the error message. If no, then create the archived entry of the listing of interest in the `archived_room_listing` table: `Property` controller → service → `Booking` module → service → repository → database
    4. Finally, the backend Property service deletes the original listing from `room_listing` table: Property service → repository → database

## 3. One thing that can go wrong
For adding room listing, since `room_discount` is in a different module, its inserting operation is seperate and can fail if the module fails to connect to the database, resulting in the room listing unassigned with a discount package.

