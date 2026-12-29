-- Fills one made-up city with 2,000 branches and 10,000 rooms for bench.mjs. Local only. Safe to run twice.
INSERT INTO city (id, country_code, name, time_zone)
VALUES ('00000000-0000-0000-0000-0000000000cb', 'US', 'Benchville', 'America/New_York') ON CONFLICT DO NOTHING;

INSERT INTO branch (id, provider_id, name, address, city_id)
SELECT md5('bench-branch-' || n)::uuid, md5('bench-provider-' || n)::uuid, 'Branch ' || n, n || ' Example Street',
       '00000000-0000-0000-0000-0000000000cb'
FROM generate_series(1, 2000) n ON CONFLICT DO NOTHING;

INSERT INTO room_listing (id, branch_id, name, bed_type, quantity, capacity, price_per_night, currency,
                          provider_category, provider_bookable, search_text)
SELECT md5('bench-room-' || n || '-' || r)::uuid, md5('bench-branch-' || n)::uuid, 'Room ' || r, 'DOUBLE_BED',
       3, 2, 10000 + r, 'USD', 'HOTEL', true, to_tsvector('simple', 'Room Double bed Free WiFi Hotel')
FROM generate_series(1, 2000) n, generate_series(1, 5) r ON CONFLICT DO NOTHING;

INSERT INTO room_amenity (room_id, amenity_code)
SELECT md5('bench-room-' || n || '-' || r)::uuid, 'FREE_WIFI'
FROM generate_series(1, 2000) n, generate_series(1, 5) r ON CONFLICT DO NOTHING;

ANALYZE branch, room_listing, room_amenity;
