-- Small reference-data example. Full domain migrations remain with their slice owners.
CREATE TABLE country (
    code VARCHAR(2) PRIMARY KEY,
    name VARCHAR(100) NOT NULL
);
INSERT INTO country (code, name) VALUES ('US', 'United States'), ('CA', 'Canada');
