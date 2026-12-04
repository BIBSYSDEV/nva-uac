-- For unit.csv: one row per unit.
-- A root points at itself in the source and gets no parent here.
-- An acronym that is blank becomes missing; the test is the one the target applies.
SELECT institusjonsnr || '.' || avdnr || '.' || undavdnr || '.' || gruppenr AS "identifier",
       CASE
           WHEN institusjonsnr = institusjonsnr_org_under
               AND avdnr = avdnr_org_under
               AND undavdnr = undavdnr_org_under
               AND gruppenr = gruppenr_org_under
               THEN NULL
           ELSE institusjonsnr_org_under || '.' || avdnr_org_under || '.'
               || undavdnr_org_under || '.' || gruppenr_org_under
           END                                                                 AS "parent_identifier",
       CASE WHEN REGEXP_LIKE(stedakronym, '[^[:space:]]') THEN stedakronym END AS "acronym"
FROM frida.sted
ORDER BY institusjonsnr, avdnr, undavdnr, gruppenr;
