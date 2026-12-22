CREATE TABLE city (
    id UUID PRIMARY KEY,
    country_code VARCHAR(2) NOT NULL REFERENCES country(code),
    name TEXT NOT NULL,
    time_zone TEXT NOT NULL
);

CREATE UNIQUE INDEX city_country_name_idx ON city(country_code, lower(name));
