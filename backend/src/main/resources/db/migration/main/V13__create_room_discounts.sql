-- Property owns room_listing; room_id deliberately has no cross-module FK.
CREATE TABLE room_discount (
    room_id UUID PRIMARY KEY,
    package_id UUID NOT NULL REFERENCES discount_package(id),
    assigned_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX room_discount_package_idx ON room_discount(package_id);
