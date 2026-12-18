CREATE SCHEMA IF NOT EXISTS staging;

CREATE TABLE IF NOT EXISTS staging.unit (
    identifier text PRIMARY KEY,
    parent_identifier text,
    acronym text
);

-- Columns added after the first rehearsal. CREATE TABLE IF NOT EXISTS leaves a table made before
-- them as it is, so they are added here, to new and old tables alike.
ALTER TABLE staging.unit
    ADD COLUMN IF NOT EXISTS country text,
    ADD COLUMN IF NOT EXISTS active text;

CREATE TABLE IF NOT EXISTS staging.unit_name (
    identifier text NOT NULL,
    language text NOT NULL,
    text text NOT NULL,
    PRIMARY KEY (identifier, language)
);

CREATE TABLE IF NOT EXISTS staging.unit_part (
    parent_identifier text NOT NULL,
    child_identifier text NOT NULL,
    PRIMARY KEY (parent_identifier, child_identifier)
);

CREATE TABLE IF NOT EXISTS staging.unit_replacement (
    identifier text NOT NULL,
    replaced_by text NOT NULL,
    replaced_at text,
    PRIMARY KEY (identifier, replaced_by)
);
