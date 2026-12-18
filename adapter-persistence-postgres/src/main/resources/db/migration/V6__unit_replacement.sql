-- Cristin's change log of units: each row says that a unit was replaced by another, and when. The
-- time is Cristin's local time without a zone, as Cristin stores it. A unit that is gone from
-- Cristin lives on only here, and a row can point at an identifier that never was a unit, so the
-- table refers to no unit. A lookup follows the rows from a unit to the end of its chain.
CREATE TABLE unit_replacement (
    identifier varchar(39) NOT NULL,
    replaced_by varchar(39) NOT NULL,
    replaced_at timestamp NOT NULL,
    PRIMARY KEY (identifier, replaced_by)
);

-- Like the checks of V1: the form of an identifier, and no row from a unit to itself.
-- [jooq ignore start]
ALTER TABLE unit_replacement
    ADD CONSTRAINT unit_replacement_identifier_form
        CHECK (identifier ~ '^(0|[1-9][0-9]{0,8})(\.(0|[1-9][0-9]{0,8})){3}$'),
    ADD CONSTRAINT unit_replacement_replaced_by_form
        CHECK (replaced_by ~ '^(0|[1-9][0-9]{0,8})(\.(0|[1-9][0-9]{0,8})){3}$'),
    ADD CONSTRAINT unit_replacement_is_not_to_itself
        CHECK (identifier <> replaced_by);
-- [jooq ignore stop]
