
CREATE TABLE city (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    country_code CHAR(2) NOT NULL,
    name TEXT NOT NULL,
    time_zone TEXT,

    CONSTRAINT fk_city_country
        FOREIGN KEY (country_code)
        REFERENCES country (code)
);

INSERT INTO city (country_code, name, time_zone) VALUES

-- US: Pacific Time
('US', 'Los Angeles', 'America/Los_Angeles'),
('US', 'San Francisco', 'America/Los_Angeles'),
('US', 'San Diego', 'America/Los_Angeles'),
('US', 'Seattle', 'America/Los_Angeles'),
('US', 'Las Vegas', 'America/Los_Angeles'),
('US', 'Portland', 'America/Los_Angeles'),
('US', 'Sacramento', 'America/Los_Angeles'),
('US', 'San Jose', 'America/Los_Angeles'),
('US', 'Oakland', 'America/Los_Angeles'),
('US', 'Anaheim', 'America/Los_Angeles'),
('US', 'Long Beach', 'America/Los_Angeles'),
('US', 'Santa Monica', 'America/Los_Angeles'),
('US', 'Beverly Hills', 'America/Los_Angeles'),
('US', 'Pasadena', 'America/Los_Angeles'),
('US', 'Irvine', 'America/Los_Angeles'),
('US', 'Santa Ana', 'America/Los_Angeles'),
('US', 'Tacoma', 'America/Los_Angeles'),
('US', 'Spokane', 'America/Los_Angeles'),
('US', 'Reno', 'America/Los_Angeles'),
('US', 'Eugene', 'America/Los_Angeles'),

-- Canada: Eastern Time
('CA', 'Toronto', 'America/Toronto'),
('CA', 'Montreal', 'America/Toronto'),
('CA', 'Ottawa', 'America/Toronto'),
('CA', 'Quebec City', 'America/Toronto'),
('CA', 'Hamilton', 'America/Toronto'),
('CA', 'Mississauga', 'America/Toronto'),
('CA', 'Brampton', 'America/Toronto'),
('CA', 'London', 'America/Toronto'),
('CA', 'Windsor', 'America/Toronto'),
('CA', 'Kitchener', 'America/Toronto'),
('CA', 'Waterloo', 'America/Toronto'),
('CA', 'Markham', 'America/Toronto'),
('CA', 'Vaughan', 'America/Toronto'),
('CA', 'Niagara Falls', 'America/Toronto'),
('CA', 'Kingston', 'America/Toronto'),
('CA', 'Oshawa', 'America/Toronto'),
('CA', 'Barrie', 'America/Toronto'),
('CA', 'Guelph', 'America/Toronto'),
('CA', 'St. Catharines', 'America/Toronto'),
('CA', 'Peterborough', 'America/Toronto');