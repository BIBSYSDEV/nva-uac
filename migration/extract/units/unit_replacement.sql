-- For unit_replacement.csv: one row per row in Cristin's change log, from the unit that was moved
-- or merged to the unit that took over, and when, in Cristin's local time. Every row is kept, also
-- those from units that are still listed, since a chain from another unit can pass through them.
-- Only these columns are read from the log.
SELECT l.institusjonsnr_fra || '.' || l.avdnr_fra || '.' || l.undavdnr_fra || '.' || l.gruppenr_fra AS "identifier",
       l.institusjonsnr_til || '.' || l.avdnr_til || '.' || l.undavdnr_til || '.' || l.gruppenr_til AS "replaced_by",
       TO_CHAR(l.dato_endring_gjfort, 'YYYY-MM-DD"T"HH24:MI:SS')                                    AS "replaced_at"
FROM frida.sted_endringslogg l
ORDER BY l.institusjonsnr_fra, l.avdnr_fra, l.undavdnr_fra, l.gruppenr_fra,
         l.institusjonsnr_til, l.avdnr_til, l.undavdnr_til, l.gruppenr_til;
