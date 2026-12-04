-- For unit_name.csv: one row per unit and language in which it has a name.
-- A name that is missing or blank gives no row; the test is the one the target applies.
SELECT "identifier", "language", "text"
FROM (SELECT institusjonsnr,
             avdnr,
             undavdnr,
             gruppenr,
             institusjonsnr || '.' || avdnr || '.' || undavdnr || '.' || gruppenr AS "identifier",
             'nb'                                                                 AS "language",
             stednavn_bokmal                                                      AS "text"
      FROM frida.sted
      UNION ALL
      SELECT institusjonsnr,
             avdnr,
             undavdnr,
             gruppenr,
             institusjonsnr || '.' || avdnr || '.' || undavdnr || '.' || gruppenr,
             'nn',
             stednavn_nynorsk
      FROM frida.sted
      UNION ALL
      SELECT institusjonsnr,
             avdnr,
             undavdnr,
             gruppenr,
             institusjonsnr || '.' || avdnr || '.' || undavdnr || '.' || gruppenr,
             'en',
             stednavn_engelsk
      FROM frida.sted)
WHERE REGEXP_LIKE("text", '[^[:space:]]')
ORDER BY institusjonsnr, avdnr, undavdnr, gruppenr, "language";
