\set ON_ERROR_STOP on
-- Run after schema.sql on a local test database.
BEGIN;

INSERT INTO users (username, vk_id)
VALUES ('demo-organizer', 'demo-organizer'), ('demo-player-one', 'demo-player-one'),
       ('demo-player-two', 'demo-player-two')
ON CONFLICT (username) DO NOTHING;

INSERT INTO tournaments (
    admin_id, sport_id, title, regulations, participation_type, format, status,
    reg_start_date, reg_end_date, start_date, end_date, max_participants
)
SELECT u.id, s.id, 'Демонстрационный турнир', 'Матчи проводятся до одной победы.',
       'SOLO', 'SINGLE_ELIMINATION', 'REGISTRATION', LOCALTIMESTAMP - interval '1 day',
       LOCALTIMESTAMP + interval '1 day', LOCALTIMESTAMP + interval '2 days',
       LOCALTIMESTAMP + interval '3 days', 4
FROM users u CROSS JOIN sports s
WHERE u.username = 'demo-organizer' AND s.name = 'Counter-Strike 2'
  AND NOT EXISTS (SELECT 1 FROM tournaments t WHERE t.admin_id = u.id AND t.title = 'Демонстрационный турнир');

INSERT INTO tournament_applications (tournament_id, user_id, status, creation_date)
SELECT t.id, u.id, 'PENDING', LOCALTIMESTAMP
FROM tournaments t CROSS JOIN users u JOIN users organizer ON organizer.username = 'demo-organizer'
WHERE t.admin_id = organizer.id AND t.title = 'Демонстрационный турнир'
  AND t.status = 'REGISTRATION' AND LOCALTIMESTAMP >= t.reg_start_date AND LOCALTIMESTAMP < t.reg_end_date
  AND u.username IN ('demo-player-one', 'demo-player-two')
  AND NOT EXISTS (
      SELECT 1 FROM tournament_applications a WHERE a.tournament_id = t.id AND a.user_id = u.id
  );

DO $$
DECLARE
    application_id INT;
BEGIN
    FOR application_id IN
        SELECT a.id FROM tournament_applications a
        JOIN tournaments t ON t.id = a.tournament_id
        JOIN users organizer ON organizer.id = t.admin_id
        JOIN users player ON player.id = a.user_id
        WHERE organizer.username = 'demo-organizer' AND t.title = 'Демонстрационный турнир'
          AND t.status = 'REGISTRATION' AND a.status = 'PENDING'
          AND player.username IN ('demo-player-one', 'demo-player-two')
    LOOP
        CALL moderate_application(application_id, true);
    END LOOP;
END;
$$;

COMMIT;
