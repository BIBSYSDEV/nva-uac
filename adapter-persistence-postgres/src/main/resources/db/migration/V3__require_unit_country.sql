-- Every unit has a country. The units loaded before the extract carried the country have none, so
-- they are removed, and their names with them; the next rehearsal loads them again, with it. This
-- removes rows only because nva-uac is not yet the source of the units: once it is, a column is
-- made NOT NULL only after its values are in place.
DELETE FROM unit
WHERE country IS NULL;

ALTER TABLE unit
    ALTER COLUMN country SET NOT NULL;
