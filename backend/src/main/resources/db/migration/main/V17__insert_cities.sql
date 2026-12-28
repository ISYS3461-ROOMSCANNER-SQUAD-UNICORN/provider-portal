INSERT INTO city (id, country_code, name, time_zone)
SELECT gen_random_uuid(), city_values.*
FROM (VALUES

-- US: Pacific Time
('US', 'Anaheim', 'America/Los_Angeles'),
('US', 'Beverly Hills', 'America/Los_Angeles'),
('US', 'Eugene', 'America/Los_Angeles'),
('US', 'Irvine', 'America/Los_Angeles'),
('US', 'Las Vegas', 'America/Los_Angeles'),
('US', 'Long Beach', 'America/Los_Angeles'),
('US', 'Los Angeles', 'America/Los_Angeles'),
('US', 'Oakland', 'America/Los_Angeles'),
('US', 'Pasadena', 'America/Los_Angeles'),
('US', 'Portland', 'America/Los_Angeles'),
('US', 'Reno', 'America/Los_Angeles'),
('US', 'Sacramento', 'America/Los_Angeles'),
('US', 'San Diego', 'America/Los_Angeles'),
('US', 'San Francisco', 'America/Los_Angeles'),
('US', 'San Jose', 'America/Los_Angeles'),
('US', 'Santa Ana', 'America/Los_Angeles'),
('US', 'Santa Monica', 'America/Los_Angeles'),
('US', 'Seattle', 'America/Los_Angeles'),
('US', 'Spokane', 'America/Los_Angeles'),
('US', 'Tacoma', 'America/Los_Angeles'),

-- Canada: Eastern Time
('CA', 'Barrie', 'America/Toronto'),
('CA', 'Brampton', 'America/Toronto'),
('CA', 'Guelph', 'America/Toronto'),
('CA', 'Hamilton', 'America/Toronto'),
('CA', 'Kingston', 'America/Toronto'),
('CA', 'Kitchener', 'America/Toronto'),
('CA', 'London', 'America/Toronto'),
('CA', 'Markham', 'America/Toronto'),
('CA', 'Mississauga', 'America/Toronto'),
('CA', 'Montreal', 'America/Toronto'),
('CA', 'Niagara Falls', 'America/Toronto'),
('CA', 'Oshawa', 'America/Toronto'),
('CA', 'Ottawa', 'America/Toronto'),
('CA', 'Peterborough', 'America/Toronto'),
('CA', 'Quebec City', 'America/Toronto'),
('CA', 'St. Catharines', 'America/Toronto'),
('CA', 'Toronto', 'America/Toronto'),
('CA', 'Vaughan', 'America/Toronto'),
('CA', 'Waterloo', 'America/Toronto'),
('CA', 'Windsor', 'America/Toronto')) AS city_values(country_code, name, time_zone)
-- Some databases already have a few of these cities from the test data.
ON CONFLICT DO NOTHING;
