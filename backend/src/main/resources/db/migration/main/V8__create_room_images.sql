CREATE TABLE room_image (
    id UUID PRIMARY KEY,
    room_id UUID NOT NULL REFERENCES room_listing(id),
    file_path TEXT NOT NULL,
    sort_order INTEGER NOT NULL CHECK (sort_order >= 0)
);

CREATE INDEX room_image_room_order_idx ON room_image(room_id, sort_order);
