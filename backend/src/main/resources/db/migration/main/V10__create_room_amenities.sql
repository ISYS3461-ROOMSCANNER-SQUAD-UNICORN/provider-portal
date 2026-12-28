CREATE TABLE room_amenity (
    room_id UUID NOT NULL REFERENCES room_listing(id),
    amenity_code TEXT NOT NULL REFERENCES amenity(code),
    PRIMARY KEY (room_id, amenity_code)
);

CREATE INDEX room_amenity_code_idx ON room_amenity(amenity_code);
