-- TODO: Check with team if any extra / missing fields to include/exclude
-- TODO: Check weight of each field

CREATE OR REPLACE FUNCTION room_listing_search_text_update() RETURNS trigger AS $$
DECLARE
    amenity_text TEXT;
    v_branch_name TEXT;
    v_company_name TEXT;
BEGIN
    -- Concatinate room listing's assigned amenities labels into variable amenity_text 
    -- Ex: "Free Wifi Pets allowed"
    SELECT string_agg(a.label, ' ') INTO amenity_text
    FROM room_amenity ra JOIN amenity a ON a.code = ra.amenity_code
    WHERE ra.room_id = NEW.id;

    -- Branch, company name of listing
    SELECT b.name, pa.company_name
    INTO v_branch_name, v_company_name
    FROM branch b
    JOIN provider_account pa ON pa.id = b.provider_id
    WHERE b.id = NEW.branch_id;

    -- Formulate value for search_text column
    NEW.search_text :=
        -- Room listing name
        setweight(to_tsvector('simple', coalesce(NEW.name, '')), 'C')

        -- Room listing description
        || setweight(to_tsvector('simple', coalesce(NEW.description, '')), 'B')

        -- Bed type
        || setweight(to_tsvector('simple', coalesce(
            CASE NEW.bed_type
                WHEN 'BUNK_BED' THEN 'bunk bed'
                WHEN 'SINGLE_TWIN_BED' THEN 'single bed twin bed'
                WHEN 'DOUBLE_BED' THEN 'double bed'
                ELSE ''
            END, '')), 'C')

        -- Category
        || setweight(to_tsvector('simple',
            CASE NEW.provider_category
                WHEN 'RESORT' THEN 'resort'
                WHEN 'HOTEL' THEN 'hotel'
                WHEN 'MOTEL_HOSTEL' THEN 'motel hostel'
                WHEN 'HOMESTAY' THEN 'homestay home stay'
                ELSE ''
            ), 'C')

        -- Amenities
        || setweight(to_tsvector('simple', coalesce(amenity_text, '')), 'C')

        -- Names: room listing's branch, company
        || setweight(to_tsvector('simple', coalesce(v_branch_name, '')), 'A')
        || setweight(to_tsvector('simple', coalesce(v_company_name, '')), 'B');

    RETURN NEW;
END;
$$ LANGUAGE plpgsql;

-- Trigger 1: inserts / updates in table room_listing (on specific columns)
CREATE TRIGGER room_listing_search_text_trigger 
    BEFORE INSERT OR UPDATE OF
        name,
        description,
        bed_type,
        provider_category
    ON room_listing FOR EACH ROW EXECUTE PROCEDURE room_listing_search_text_update();


-- Trigger 2: changes in table room_amenity
CREATE FUNCTION room_amenity_join_room_listing() RETURNS trigger AS $$
BEGIN
    -- Indirectly activate trigger 1
    UPDATE room_listing SET id = id WHERE id = COALESCE(NEW.room_id, OLD.room_id);
    RETURN NULL; -- return value is ignored for an AFTER trigger
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER room_amenity_join_room_listing_trigger AFTER INSERT OR UPDATE OR DELETE
    ON room_amenity FOR EACH ROW EXECUTE PROCEDURE room_amenity_join_room_listing();

-- Trigger 3: branch name updates in table branch
CREATE FUNCTION branch_join_room_listings() RETURNS trigger AS $$
BEGIN
    IF NEW.name IS DISTINCT FROM OLD.name
    THEN
        -- Indirectly activate trigger 1
        UPDATE room_listing SET id = id WHERE branch_id = NEW.id;
    END IF;
    RETURN NULL;
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER branch_join_room_listings_trigger AFTER UPDATE
    ON branch FOR EACH ROW EXECUTE PROCEDURE branch_join_room_listings();

-- Trigger 4: company name updates in table provider_account
CREATE FUNCTION provider_account_touch_room_listings() RETURNS trigger AS $$
BEGIN
    IF NEW.company_name IS DISTINCT FROM OLD.company_name THEN
        -- Indirectly activate trigger 1
        UPDATE room_listing SET id = id
        WHERE branch_id IN (SELECT id FROM branch WHERE provider_id = NEW.id);
    END IF;
    RETURN NULL;
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER provider_account_touch_room_listings_trigger AFTER UPDATE
    ON provider_account FOR EACH ROW EXECUTE PROCEDURE provider_account_touch_room_listings();