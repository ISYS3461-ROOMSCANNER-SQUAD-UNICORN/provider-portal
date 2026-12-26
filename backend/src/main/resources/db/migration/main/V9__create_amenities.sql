CREATE TABLE amenity (
    code TEXT PRIMARY KEY,
    label TEXT NOT NULL
);

INSERT INTO amenity (code, label) VALUES
    ('FREE_WIFI', 'Free WiFi'),
    ('KITCHEN', 'Kitchen'),
    ('WASHING_MACHINE', 'Washing machine'),
    ('PETS_ALLOWED', 'Pets allowed'),
    ('PRIVATE_BATHROOM', 'Private bathroom'),
    ('AIR_CONDITIONING', 'Air conditioning'),
    ('DISABLED_FACILITIES', 'Disabled facilities');
