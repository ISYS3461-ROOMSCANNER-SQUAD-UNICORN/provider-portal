CREATE TABLE room_listing (
    id UUID PRIMARY KEY,
    branch_id UUID NOT NULL REFERENCES branch(id),
    name TEXT NOT NULL,
    bed_type TEXT NOT NULL CHECK (bed_type IN ('BUNK_BED', 'SINGLE_TWIN_BED', 'DOUBLE_BED')),
    quantity INTEGER NOT NULL CHECK (quantity > 0),
    -- Team meeting 15 Dec 2026: one combined adult/child limit per room.
    capacity INTEGER NOT NULL CHECK (capacity > 0),
    price_per_night INTEGER NOT NULL CHECK (price_per_night >= 0),
    currency CHAR(3) NOT NULL CHECK (currency = 'USD'),
    description TEXT,
    search_text TSVECTOR NOT NULL DEFAULT ''::tsvector,
    provider_category TEXT CHECK (provider_category IN ('RESORT', 'HOTEL', 'MOTEL_HOSTEL', 'HOMESTAY')),
    provider_bookable BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX room_listing_branch_idx ON room_listing(branch_id);
CREATE INDEX room_listing_search_idx ON room_listing USING GIN(search_text);
