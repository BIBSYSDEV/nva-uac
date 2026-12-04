-- For unit_part.csv: one row per parent and child, which is the relation of unit.sql read from
-- the parent. The roots, which point at themselves, are left out.
SELECT institusjonsnr_org_under || '.' || avdnr_org_under || '.'
           || undavdnr_org_under || '.' || gruppenr_org_under               AS "parent_identifier",
       institusjonsnr || '.' || avdnr || '.' || undavdnr || '.' || gruppenr AS "child_identifier"
FROM frida.sted
WHERE NOT (institusjonsnr = institusjonsnr_org_under
    AND avdnr = avdnr_org_under
    AND undavdnr = undavdnr_org_under
    AND gruppenr = gruppenr_org_under)
ORDER BY institusjonsnr, avdnr, undavdnr, gruppenr;
