-- A few units for local development. Flyway reads this directory in dev mode only. It runs again
-- whenever this file changes, so it first removes the units it added before.
DELETE FROM unit;

INSERT INTO unit (identifier, acronym, parent_identifier, country, active)
VALUES ('185.90.0.0', 'UiO', NULL, 'NO', true),
       ('185.15.0.0', NULL, '185.90.0.0', 'NO', true),
       ('185.15.2.0', NULL, '185.15.0.0', 'NO', true);

INSERT INTO unit_label (unit_identifier, language, text)
VALUES ('185.90.0.0', 'nb', 'Universitetet i Oslo'),
       ('185.90.0.0', 'en', 'University of Oslo'),
       ('185.15.0.0', 'nb', 'Et fakultet'),
       ('185.15.0.0', 'en', 'A faculty'),
       ('185.15.2.0', 'nb', 'Et institutt');
