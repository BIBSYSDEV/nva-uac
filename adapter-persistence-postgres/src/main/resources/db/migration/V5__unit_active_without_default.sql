-- The load now writes whether each unit is active, so the default V4 gave the units loaded before
-- it goes: a unit written without the state is refused rather than made active.
ALTER TABLE unit
    ALTER COLUMN active DROP DEFAULT;
