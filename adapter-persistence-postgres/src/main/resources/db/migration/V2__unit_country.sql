-- The country a unit is in, as a code in the form of ISO 3166-1 alpha-2. The column starts out
-- nullable, so that the code which reads and writes it can come in steps; V3 makes it NOT NULL.
ALTER TABLE unit
    ADD COLUMN country varchar(2);

-- Mirrors CountryCode in core. Like the checks in V1, it is hidden from the jOOQ code generator.
-- [jooq ignore start]
ALTER TABLE unit
    ADD CONSTRAINT unit_country_form
        CHECK (country ~ '^[A-Z]{2}$');
-- [jooq ignore stop]
