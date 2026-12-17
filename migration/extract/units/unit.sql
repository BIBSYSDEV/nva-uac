-- For unit.csv: one row per unit.
-- A root points at itself in the source and gets no parent here.
-- An acronym that is blank becomes missing; the test is the one the target applies.
-- A unit without a country code of its own gets its institution's.
-- A unit is active when Cristin lists it; any other status than J or N becomes missing.
SELECT s.institusjonsnr || '.' || s.avdnr || '.' || s.undavdnr || '.' || s.gruppenr AS "identifier",
       CASE
           WHEN s.institusjonsnr = s.institusjonsnr_org_under
               AND s.avdnr = s.avdnr_org_under
               AND s.undavdnr = s.undavdnr_org_under
               AND s.gruppenr = s.gruppenr_org_under
               THEN NULL
           ELSE s.institusjonsnr_org_under || '.' || s.avdnr_org_under || '.'
               || s.undavdnr_org_under || '.' || s.gruppenr_org_under
           END                                                                     AS "parent_identifier",
       CASE WHEN REGEXP_LIKE(s.stedakronym, '[^[:space:]]') THEN s.stedakronym END AS "acronym",
       NVL(s.landkode, i.landkode)                                                 AS "country",
       CASE s.status_skal_listes WHEN 'J' THEN 'true' WHEN 'N' THEN 'false' END    AS "active"
FROM frida.sted s
         LEFT JOIN frida.institusjon i ON i.institusjonsnr = s.institusjonsnr
ORDER BY s.institusjonsnr, s.avdnr, s.undavdnr, s.gruppenr;
