-- Whether a unit is active, which is what Cristin calls listed; its end date is not used. The
-- units loaded before the extract carried the state count as active until the next rehearsal
-- replaces them. The default is there for them only: V5 drops it once the load writes the column,
-- so that nothing becomes active by leaving the column out.
ALTER TABLE unit
    ADD COLUMN active boolean NOT NULL DEFAULT true;
