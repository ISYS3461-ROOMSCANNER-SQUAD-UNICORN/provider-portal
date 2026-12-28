-- Local demo rooms for trying SEARCH-01. Safe to run twice.
INSERT INTO city (id, country_code, name, time_zone) VALUES
    ('00000000-0000-0000-0000-0000000000c1', 'US', 'Boston', 'America/New_York'),
    ('00000000-0000-0000-0000-0000000000c2', 'CA', 'Toronto', 'America/Toronto')
ON CONFLICT DO NOTHING;

INSERT INTO branch (id, provider_id, name, address, city_id) VALUES
    ('00000000-0000-0000-0000-0000000000b1', '00000000-0000-0000-0000-0000000000a1', 'Back Bay', '100 Example Street',
     (SELECT id FROM city WHERE country_code = 'US' AND lower(name) = 'boston')),
    ('00000000-0000-0000-0000-0000000000b2', '00000000-0000-0000-0000-0000000000a1', 'Harbor', '5 Example Wharf',
     (SELECT id FROM city WHERE country_code = 'US' AND lower(name) = 'boston')),
    ('00000000-0000-0000-0000-0000000000b3', '00000000-0000-0000-0000-0000000000a2', 'Downtown', '1 Example Avenue',
     (SELECT id FROM city WHERE country_code = 'CA' AND lower(name) = 'toronto'))
ON CONFLICT DO NOTHING;

INSERT INTO room_listing (id, branch_id, name, bed_type, quantity, capacity, price_per_night,
                          currency, provider_category, provider_bookable, search_text) VALUES
    ('00000000-0000-0000-0000-000000000011', '00000000-0000-0000-0000-0000000000b1', 'City room', 'DOUBLE_BED',
     3, 2, 12000, 'USD', 'HOTEL', true, to_tsvector('simple', 'City room Double bed Free WiFi Hotel')),
    ('00000000-0000-0000-0000-000000000012', '00000000-0000-0000-0000-0000000000b1', 'Family room', 'SINGLE_TWIN_BED',
     2, 4, 9000, 'USD', 'HOTEL', true, to_tsvector('simple', 'Family room Single twin bed Free WiFi Kitchen Hotel')),
    ('00000000-0000-0000-0000-000000000013', '00000000-0000-0000-0000-0000000000b2', 'Bunk room', 'BUNK_BED',
     4, 1, 4500, 'USD', 'HOTEL', true, to_tsvector('simple', 'Bunk room Bunk bed Hotel')),
    ('00000000-0000-0000-0000-000000000014', '00000000-0000-0000-0000-0000000000b3', 'Lake room', 'DOUBLE_BED',
     1, 2, 15000, 'USD', 'HOTEL', true, to_tsvector('simple', 'Lake room Double bed Free WiFi Hotel'))
ON CONFLICT DO NOTHING;

INSERT INTO room_amenity (room_id, amenity_code) VALUES
    ('00000000-0000-0000-0000-000000000011', 'FREE_WIFI'),
    ('00000000-0000-0000-0000-000000000012', 'FREE_WIFI'),
    ('00000000-0000-0000-0000-000000000012', 'KITCHEN'),
    ('00000000-0000-0000-0000-000000000014', 'FREE_WIFI')
ON CONFLICT DO NOTHING;
