CREATE TABLE archived_room_listing (
    id UUID PRIMARY KEY,
    branch_id UUID NOT NULL REFERENCES branch(id),
    name TEXT NOT NULL,
    bed_type TEXT NOT NULL CHECK (bed_type IN ('BUNK_BED', 'SINGLE_TWIN_BED', 'DOUBLE_BED')),
    quantity INTEGER NOT NULL CHECK (quantity > 0),
    capacity INTEGER NOT NULL CHECK (capacity > 0),
    price_per_night INTEGER NOT NULL CHECK (price_per_night >= 0),
    currency CHAR(3) NOT NULL CHECK (currency = 'USD'),
    description TEXT,
    amenities JSONB NOT NULL CHECK (jsonb_typeof(amenities) = 'array'),
    images JSONB NOT NULL CHECK (jsonb_typeof(images) = 'array'),
    created_at TIMESTAMPTZ NOT NULL,
    archived_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX archived_room_listing_branch_idx ON archived_room_listing(branch_id);
