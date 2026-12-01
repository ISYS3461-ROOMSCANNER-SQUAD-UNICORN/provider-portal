# S2 feature walkthrough

## 1. Feature: Add a room listing
- Objective: Add room listing with amenities and a discount package
- Steps:
    1. User goes to the Property/Branch detail page which renders a Room Listing form (RoomListingForm)
    2. The listing form component uses useRoomListingForm hook to tell roomListingService to request selectable values (amenities, discount packages) from the backend for selectable input fields: RoomListingForm → useRoomListingForm → roomListingService. Backend (`Property` & `Discount` modules) gets list of selectable values from database (table `amenity` & `discount_package`) to return to frontend: `Property` & `Discount` controller → service → repository → database
    4. User fill the form with details about the listing, including photos, and click "Add".
    5. RoomListingForm uses useRoomListingForm hook to tell roomListingService to request a presigned URL for uploading photos: RoomListingForm → useRoomListingForm → roomListingService. Backend `Property` module generate the URL for Cloudflare R2, along with the image keys/paths for each photo to respond: `Property` controller → service
    6. Hook useRoomListingForm uploads photos to Cloudflare R2 storage with presigned URL: useRoomListingForm → Cloudflare R2
    7. Hook useRoomListingForm sends form input values and uploaded image keys/paths to the backend: useRoomListingForm → roomListingService. Backend Propety module saves new listing to `room_listing` table and relevant linked tables (`room_image`, `room_amenity`): Property controller → service → repository → database. `Property` service then calls `Discount` module to save the assigned discount package - room listing record to `room_discount`: `Property` service → `Discount` controller → service → repository → database.

## 2. Feature: Delete room listing
- Objective: Delete (Archive) room listing
- Steps:




