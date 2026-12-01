-- Spring Boot uses ;; to leave semicolons inside PostgreSQL DO blocks intact.
DO $$
BEGIN
    CREATE TYPE enum_participation_type AS ENUM ('SOLO', 'TEAM');
EXCEPTION WHEN duplicate_object THEN NULL;
END;
$$;;

DO $$
BEGIN
    CREATE TYPE enum_format AS ENUM ('SINGLE_ELIMINATION', 'DOUBLE_ELIMINATION', 'ROUND_ROBIN', 'SWISS');
EXCEPTION WHEN duplicate_object THEN NULL;
END;
$$;;

DO $$
BEGIN
    CREATE TYPE enum_status_tournaments AS ENUM ('DRAFT', 'REGISTRATION', 'ONGOING', 'FINISHED', 'CANCELLED');
EXCEPTION WHEN duplicate_object THEN NULL;
END;
$$;;

DO $$
BEGIN
    CREATE TYPE enum_status_applications AS ENUM ('PENDING', 'APPROVED', 'REJECTED');
EXCEPTION WHEN duplicate_object THEN NULL;
END;
$$;;

DO $$
BEGIN
    CREATE TYPE enum_status_match AS ENUM ('SCHEDULED', 'LIVE', 'FINISHED', 'CANCELLED');
EXCEPTION WHEN duplicate_object THEN NULL;
END;
$$;;

DO $$
BEGIN
    CREATE TYPE enum_status_game AS ENUM ('PENDING', 'LIVE', 'FINISHED');
EXCEPTION WHEN duplicate_object THEN NULL;
END;
$$;;

DO $$
BEGIN
    CREATE TYPE enum_event_type AS ENUM ('TECH_LOSS', 'CANCEL', 'DISQUALIFICATION');
EXCEPTION WHEN duplicate_object THEN NULL;
END;
$$;;

CREATE TABLE IF NOT EXISTS users (
    id SERIAL PRIMARY KEY,
    username VARCHAR(255) NOT NULL UNIQUE,
    email VARCHAR(255) UNIQUE,
    password VARCHAR(255),
    name VARCHAR(255),
    surname VARCHAR(255),
    vk_id VARCHAR(255) UNIQUE,
    avatar_url VARCHAR(255),
    CONSTRAINT chk_users_auth_method CHECK (password IS NOT NULL OR vk_id IS NOT NULL),
    CONSTRAINT chk_users_email_format CHECK (email ~* '^[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\.[A-Za-z]{2,}$')
);;

ALTER TABLE users ALTER COLUMN email DROP NOT NULL;;

DO $$
BEGIN
    ALTER TABLE users ADD CONSTRAINT chk_users_password_email
        CHECK (password IS NULL OR email IS NOT NULL);
EXCEPTION WHEN duplicate_object THEN NULL;
END;
$$;;

ALTER TABLE users
    ADD COLUMN IF NOT EXISTS role VARCHAR(16) NOT NULL DEFAULT 'USER'
        CONSTRAINT chk_users_role CHECK (role IN ('ADMIN', 'USER'));;

ALTER TABLE users
    ADD COLUMN IF NOT EXISTS email_verification_required BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN IF NOT EXISTS email_verified_at TIMESTAMP WITH TIME ZONE;;

CREATE TABLE IF NOT EXISTS email_verification_tokens (
    user_id INTEGER PRIMARY KEY,
    token_hash VARCHAR(64) NOT NULL UNIQUE,
    issued_at TIMESTAMP WITH TIME ZONE NOT NULL,
    expires_at TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT fk_email_verification_user FOREIGN KEY (user_id) REFERENCES users (id)
        ON UPDATE CASCADE ON DELETE CASCADE
);;

CREATE TABLE IF NOT EXISTS password_reset_tokens (
    id SERIAL PRIMARY KEY,
    user_id INTEGER NOT NULL,
    token VARCHAR(255) NOT NULL,
    expires_at TIMESTAMP NOT NULL,
    CONSTRAINT fk_prt_user FOREIGN KEY (user_id) REFERENCES users (id)
        ON UPDATE CASCADE ON DELETE CASCADE
);;

CREATE TABLE IF NOT EXISTS sports (
    id SERIAL PRIMARY KEY,
    name VARCHAR(255) NOT NULL UNIQUE,
    is_cybersport BOOLEAN NOT NULL,
    supports_faceit BOOLEAN NOT NULL
);;

CREATE TABLE IF NOT EXISTS teams (
    id SERIAL PRIMARY KEY,
    captain_id INTEGER NOT NULL,
    name VARCHAR(255) NOT NULL UNIQUE,
    tag VARCHAR(10) UNIQUE,
    creation_date TIMESTAMP NOT NULL,
    CONSTRAINT chk_teams_tag_length CHECK (char_length(tag) >= 2),
    CONSTRAINT fk_teams_captain FOREIGN KEY (captain_id) REFERENCES users (id)
        ON UPDATE CASCADE ON DELETE RESTRICT
);;

CREATE TABLE IF NOT EXISTS team_members (
    id SERIAL PRIMARY KEY,
    team_id INTEGER NOT NULL,
    user_id INTEGER NOT NULL,
    CONSTRAINT uq_team_members_team_user UNIQUE (team_id, user_id),
    CONSTRAINT fk_tm_team FOREIGN KEY (team_id) REFERENCES teams (id)
        ON UPDATE CASCADE ON DELETE CASCADE,
    CONSTRAINT fk_tm_user FOREIGN KEY (user_id) REFERENCES users (id)
        ON UPDATE CASCADE ON DELETE CASCADE
);;

CREATE TABLE IF NOT EXISTS tournaments (
    id SERIAL PRIMARY KEY,
    admin_id INTEGER NOT NULL,
    sport_id INTEGER NOT NULL,
    title VARCHAR(255),
    regulations TEXT,
    participation_type enum_participation_type NOT NULL,
    format enum_format NOT NULL,
    status enum_status_tournaments NOT NULL,
    reg_start_date TIMESTAMP NOT NULL,
    reg_end_date TIMESTAMP NOT NULL,
    start_date TIMESTAMP NOT NULL,
    end_date TIMESTAMP NOT NULL,
    max_participants INTEGER NOT NULL,
    CONSTRAINT chk_tournaments_dates_timeline CHECK (
        reg_start_date < reg_end_date AND reg_end_date <= start_date AND start_date <= end_date
    ),
    CONSTRAINT chk_tournaments_min_participants CHECK (max_participants >= 2),
    CONSTRAINT fk_tournaments_admin FOREIGN KEY (admin_id) REFERENCES users (id)
        ON UPDATE CASCADE ON DELETE RESTRICT,
    CONSTRAINT fk_tournaments_sport FOREIGN KEY (sport_id) REFERENCES sports (id)
        ON UPDATE CASCADE ON DELETE RESTRICT
);;

CREATE TABLE IF NOT EXISTS referees (
    id SERIAL PRIMARY KEY,
    tournament_id INTEGER NOT NULL,
    user_id INTEGER NOT NULL,
    CONSTRAINT uq_referees_tournament_user UNIQUE (tournament_id, user_id),
    CONSTRAINT fk_referees_tournament FOREIGN KEY (tournament_id) REFERENCES tournaments (id)
        ON UPDATE CASCADE ON DELETE CASCADE,
    CONSTRAINT fk_referees_user FOREIGN KEY (user_id) REFERENCES users (id)
        ON UPDATE CASCADE ON DELETE CASCADE
);;

CREATE TABLE IF NOT EXISTS tournament_applications (
    id SERIAL PRIMARY KEY,
    tournament_id INTEGER NOT NULL,
    user_id INTEGER,
    team_id INTEGER,
    status enum_status_applications NOT NULL,
    creation_date TIMESTAMP NOT NULL,
    CONSTRAINT chk_ta_participant_xor CHECK (
        (user_id IS NOT NULL AND team_id IS NULL) OR (user_id IS NULL AND team_id IS NOT NULL)
    ),
    CONSTRAINT fk_ta_tournament FOREIGN KEY (tournament_id) REFERENCES tournaments (id)
        ON UPDATE CASCADE ON DELETE CASCADE,
    CONSTRAINT fk_ta_user FOREIGN KEY (user_id) REFERENCES users (id)
        ON UPDATE CASCADE ON DELETE SET NULL,
    CONSTRAINT fk_ta_team FOREIGN KEY (team_id) REFERENCES teams (id)
        ON UPDATE CASCADE ON DELETE SET NULL
);;

CREATE TABLE IF NOT EXISTS matches (
    id SERIAL PRIMARY KEY,
    tournament_id INTEGER NOT NULL,
    participant1 INTEGER,
    participant2 INTEGER,
    winner_id INTEGER,
    bracket_stage VARCHAR(255),
    round_number INTEGER,
    score1 INTEGER,
    score2 INTEGER,
    status enum_status_match NOT NULL,
    winner_next_match_id INTEGER,
    loser_next_match_id INTEGER,
    start_date TIMESTAMP NOT NULL,
    CONSTRAINT chk_matches_participants_distinct CHECK (
        participant1 IS NULL OR participant2 IS NULL OR participant1 <> participant2
    ),
    CONSTRAINT chk_matches_scores_non_negative CHECK (
        (score1 IS NULL AND score2 IS NULL) OR (score1 >= 0 AND score2 >= 0)
    ),
    CONSTRAINT chk_matches_winner_validity CHECK (
        winner_id IS NULL OR (participant1 IS NOT NULL AND winner_id = participant1)
            OR (participant2 IS NOT NULL AND winner_id = participant2)
    ),
    CONSTRAINT chk_matches_round_positive CHECK (round_number > 0),
    CONSTRAINT fk_matches_tournament FOREIGN KEY (tournament_id) REFERENCES tournaments (id)
        ON UPDATE CASCADE ON DELETE CASCADE,
    CONSTRAINT fk_matches_participant1 FOREIGN KEY (participant1) REFERENCES tournament_applications (id)
        ON UPDATE CASCADE ON DELETE SET NULL,
    CONSTRAINT fk_matches_participant2 FOREIGN KEY (participant2) REFERENCES tournament_applications (id)
        ON UPDATE CASCADE ON DELETE SET NULL,
    CONSTRAINT fk_matches_winner FOREIGN KEY (winner_id) REFERENCES tournament_applications (id)
        ON UPDATE CASCADE ON DELETE SET NULL,
    CONSTRAINT fk_matches_winner_next_match FOREIGN KEY (winner_next_match_id) REFERENCES matches (id)
        ON UPDATE CASCADE ON DELETE SET NULL,
    CONSTRAINT fk_matches_loser_next_match FOREIGN KEY (loser_next_match_id) REFERENCES matches (id)
        ON UPDATE CASCADE ON DELETE SET NULL
);;

CREATE TABLE IF NOT EXISTS match_games (
    id SERIAL PRIMARY KEY,
    match_id INTEGER NOT NULL,
    game_number INTEGER NOT NULL,
    score1 INTEGER NOT NULL,
    score2 INTEGER NOT NULL,
    winner_id INTEGER,
    status enum_status_game NOT NULL,
    faceit_id VARCHAR(255),
    CONSTRAINT uq_mg_match_game_number UNIQUE (match_id, game_number),
    CONSTRAINT chk_mg_values_valid CHECK (game_number > 0 AND score1 >= 0 AND score2 >= 0),
    CONSTRAINT fk_mg_match FOREIGN KEY (match_id) REFERENCES matches (id)
        ON UPDATE CASCADE ON DELETE CASCADE,
    CONSTRAINT fk_mg_winner FOREIGN KEY (winner_id) REFERENCES tournament_applications (id)
        ON UPDATE CASCADE ON DELETE SET NULL
);;

CREATE TABLE IF NOT EXISTS match_protocols (
    id SERIAL PRIMARY KEY,
    match_id INTEGER NOT NULL,
    event_type enum_event_type NOT NULL,
    description TEXT,
    created_by INTEGER NOT NULL,
    creation_date TIMESTAMP NOT NULL,
    CONSTRAINT chk_mp_description_not_empty CHECK (length(trim(description)) > 0),
    CONSTRAINT fk_mp_match FOREIGN KEY (match_id) REFERENCES matches (id)
        ON UPDATE CASCADE ON DELETE CASCADE,
    CONSTRAINT fk_mp_created_by FOREIGN KEY (created_by) REFERENCES referees (id)
        ON UPDATE CASCADE ON DELETE RESTRICT
);;

CREATE TABLE IF NOT EXISTS tournament_results (
    id SERIAL PRIMARY KEY,
    tournament_id INTEGER NOT NULL,
    participant_id INTEGER,
    place INTEGER,
    CONSTRAINT uq_tr_tournament_participant UNIQUE (tournament_id, participant_id),
    CONSTRAINT chk_tr_place_positive CHECK (place > 0),
    CONSTRAINT fk_tr_tournament FOREIGN KEY (tournament_id) REFERENCES tournaments (id)
        ON UPDATE CASCADE ON DELETE CASCADE,
    CONSTRAINT fk_tr_participant FOREIGN KEY (participant_id) REFERENCES tournament_applications (id)
        ON UPDATE CASCADE ON DELETE CASCADE
);;

ALTER TABLE matches
    ADD COLUMN IF NOT EXISTS winner_next_slot SMALLINT,
    ADD COLUMN IF NOT EXISTS loser_next_slot SMALLINT,
    ADD COLUMN IF NOT EXISTS faceit_id VARCHAR(255),
    ADD COLUMN IF NOT EXISTS faceit_faction1_slot SMALLINT,
    ADD COLUMN IF NOT EXISTS bye BOOLEAN NOT NULL DEFAULT FALSE;;

CREATE UNIQUE INDEX IF NOT EXISTS uq_matches_faceit_id ON matches(faceit_id) WHERE faceit_id IS NOT NULL;;
CREATE INDEX IF NOT EXISTS idx_tournaments_status ON tournaments(status);;
CREATE INDEX IF NOT EXISTS idx_tournaments_start_date ON tournaments(start_date);;
CREATE INDEX IF NOT EXISTS idx_matches_tournament_id ON matches(tournament_id);;
CREATE INDEX IF NOT EXISTS idx_matches_participant1 ON matches(participant1);;
CREATE INDEX IF NOT EXISTS idx_matches_participant2 ON matches(participant2);;
CREATE INDEX IF NOT EXISTS idx_matches_winner_id ON matches(winner_id);;
CREATE INDEX IF NOT EXISTS idx_matches_winner_next_match ON matches(winner_next_match_id);;
CREATE INDEX IF NOT EXISTS idx_match_games_winner_id ON match_games(winner_id);;
CREATE INDEX IF NOT EXISTS idx_tournaments_admin_id ON tournaments(admin_id);;
CREATE INDEX IF NOT EXISTS idx_match_games_match_id ON match_games(match_id);;
CREATE INDEX IF NOT EXISTS idx_tournaments_sport_id ON tournaments(sport_id);;
CREATE INDEX IF NOT EXISTS idx_tournament_results_tournament_id ON tournament_results(tournament_id);;
CREATE INDEX IF NOT EXISTS idx_tournament_results_participant_id ON tournament_results(participant_id);;
CREATE INDEX IF NOT EXISTS idx_tournament_applications_tournament_id ON tournament_applications(tournament_id);;
CREATE INDEX IF NOT EXISTS idx_tournament_applications_user_id ON tournament_applications(user_id);;
CREATE INDEX IF NOT EXISTS idx_team_members_user_id ON team_members(user_id);;
CREATE INDEX IF NOT EXISTS idx_team_members_team_id ON team_members(team_id);;
CREATE INDEX IF NOT EXISTS idx_match_protocols_created_by ON match_protocols(created_by);;
CREATE INDEX IF NOT EXISTS idx_tournaments_sport_status ON tournaments(sport_id, status);;
CREATE INDEX IF NOT EXISTS idx_password_reset_tokens_user_id_hash ON password_reset_tokens USING hash(user_id);;
CREATE INDEX IF NOT EXISTS idx_password_reset_tokens_token ON password_reset_tokens(token);;

INSERT INTO sports(name, is_cybersport, supports_faceit) VALUES
    ('Футбол', FALSE, FALSE), ('Баскетбол', FALSE, FALSE),
    ('Шахматы', FALSE, FALSE), ('Counter-Strike 2', TRUE, TRUE), ('Dota 2', TRUE, FALSE)
ON CONFLICT (name) DO NOTHING;;

CREATE OR REPLACE FUNCTION fn_check_tournament_application()
RETURNS TRIGGER LANGUAGE plpgsql AS $$
DECLARE
    tournament tournaments%ROWTYPE;
BEGIN
    SELECT * INTO tournament FROM tournaments WHERE id = NEW.tournament_id FOR UPDATE;
    IF NOT FOUND THEN RAISE EXCEPTION USING ERRCODE = 'P1001', MESSAGE = 'Tournament not found'; END IF;
    IF tournament.status <> 'REGISTRATION' OR LOCALTIMESTAMP < tournament.reg_start_date
        OR LOCALTIMESTAMP >= tournament.reg_end_date THEN
        RAISE EXCEPTION USING ERRCODE = 'P2001', MESSAGE = 'Registration is closed';
    END IF;
    IF (tournament.participation_type = 'SOLO' AND (NEW.user_id IS NULL OR NEW.team_id IS NOT NULL))
        OR (tournament.participation_type = 'TEAM' AND (NEW.team_id IS NULL OR NEW.user_id IS NOT NULL)) THEN
        RAISE EXCEPTION USING ERRCODE = 'P2002', MESSAGE = 'Invalid participant type';
    END IF;
    IF NEW.status <> 'PENDING' THEN
        RAISE EXCEPTION USING ERRCODE = 'P2008', MESSAGE = 'New applications must be pending';
    END IF;
    IF EXISTS (SELECT 1 FROM tournament_applications a WHERE a.tournament_id = NEW.tournament_id
        AND (a.user_id = NEW.user_id OR a.team_id = NEW.team_id)) THEN
        RAISE EXCEPTION USING ERRCODE = 'P2011', MESSAGE = 'Participant has already applied';
    END IF;
    IF (SELECT count(*) FROM tournament_applications WHERE tournament_id = tournament.id AND status = 'APPROVED')
        >= tournament.max_participants THEN
        RAISE EXCEPTION USING ERRCODE = 'P2006', MESSAGE = 'Participants limit exceeded';
    END IF;
    RETURN NEW;
END;
$$;;

CREATE OR REPLACE TRIGGER trg_check_application BEFORE INSERT ON tournament_applications
FOR EACH ROW EXECUTE FUNCTION fn_check_tournament_application();;

CREATE OR REPLACE FUNCTION fn_check_referee_jurisdiction()
RETURNS TRIGGER LANGUAGE plpgsql AS $$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM referees r JOIN matches m ON m.tournament_id = r.tournament_id
        WHERE r.id = NEW.created_by AND m.id = NEW.match_id) THEN
        RAISE EXCEPTION USING ERRCODE = '23514', MESSAGE = 'Referee is not assigned to the tournament';
    END IF;
    IF NEW.description IS NULL OR btrim(NEW.description) = '' THEN
        RAISE EXCEPTION USING ERRCODE = '23514', MESSAGE = 'Protocol description is required';
    END IF;
    RETURN NEW;
END;
$$;;

CREATE OR REPLACE TRIGGER trg_check_referee_jurisdiction BEFORE INSERT OR UPDATE ON match_protocols
FOR EACH ROW EXECUTE FUNCTION fn_check_referee_jurisdiction();;

CREATE OR REPLACE FUNCTION fn_place_bracket_participant(
    p_tournament INT, p_match INT, p_slot SMALLINT, p_participant INT
) RETURNS VOID LANGUAGE plpgsql AS $$
BEGIN
    IF p_match IS NULL OR p_participant IS NULL THEN RETURN; END IF;
    UPDATE matches
    SET participant1 = CASE WHEN p_slot = 1 OR (p_slot IS NULL AND participant1 IS NULL)
            THEN p_participant ELSE participant1 END,
        participant2 = CASE WHEN p_slot = 2 OR (p_slot IS NULL AND participant1 IS NOT NULL AND participant2 IS NULL)
            THEN p_participant ELSE participant2 END
    WHERE id = p_match AND tournament_id = p_tournament AND status = 'SCHEDULED'
      AND ((p_slot = 1 AND (participant1 IS NULL OR participant1 = p_participant))
           OR (p_slot = 2 AND (participant2 IS NULL OR participant2 = p_participant))
           OR (p_slot IS NULL AND (participant1 IS NULL OR participant2 IS NULL)));
    IF NOT FOUND THEN
        RAISE EXCEPTION USING ERRCODE = 'P2012', MESSAGE = 'The next bracket slot is occupied or invalid';
    END IF;
END;
$$;;

CREATE OR REPLACE FUNCTION fn_advance_bracket_winner()
RETURNS TRIGGER LANGUAGE plpgsql AS $$
BEGIN
    IF NEW.status = 'FINISHED' AND NEW.winner_id IS NOT NULL AND OLD.status <> 'FINISHED' THEN
        PERFORM fn_place_bracket_participant(NEW.tournament_id, NEW.winner_next_match_id,
            NEW.winner_next_slot, NEW.winner_id);
        PERFORM fn_place_bracket_participant(NEW.tournament_id, NEW.loser_next_match_id,
            NEW.loser_next_slot, CASE WHEN NEW.winner_id = NEW.participant1 THEN NEW.participant2 ELSE NEW.participant1 END);
    END IF;
    RETURN NEW;
END;
$$;;

CREATE OR REPLACE TRIGGER trg_advance_bracket_winner AFTER UPDATE OF status, winner_id ON matches
FOR EACH ROW EXECUTE FUNCTION fn_advance_bracket_winner();;

CREATE OR REPLACE PROCEDURE register_application(p_tid INT, p_uid INT DEFAULT NULL, p_tmid INT DEFAULT NULL)
LANGUAGE plpgsql AS $$
BEGIN
    INSERT INTO tournament_applications(tournament_id, user_id, team_id, status, creation_date)
    VALUES (p_tid, p_uid, p_tmid, 'PENDING', LOCALTIMESTAMP);
END;
$$;;

CREATE OR REPLACE PROCEDURE moderate_application(p_app_id INT, p_approve BOOLEAN)
LANGUAGE plpgsql AS $$
DECLARE
    tournament tournaments%ROWTYPE;
    current_status enum_status_applications;
BEGIN
    IF p_approve IS NULL THEN RAISE EXCEPTION USING ERRCODE = 'P2003', MESSAGE = 'Decision required'; END IF;
    SELECT t.* INTO tournament FROM tournaments t JOIN tournament_applications a ON a.tournament_id = t.id
    WHERE a.id = p_app_id FOR UPDATE OF t;
    IF NOT FOUND THEN RAISE EXCEPTION USING ERRCODE = 'P2004', MESSAGE = 'Application not found'; END IF;
    SELECT status INTO current_status FROM tournament_applications WHERE id = p_app_id FOR UPDATE;
    IF NOT FOUND THEN RAISE EXCEPTION USING ERRCODE = 'P2004', MESSAGE = 'Application not found'; END IF;
    IF current_status <> 'PENDING' THEN
        RAISE EXCEPTION USING ERRCODE = 'P2005', MESSAGE = 'Application already moderated';
    END IF;
    IF tournament.status <> 'REGISTRATION' THEN
        RAISE EXCEPTION USING ERRCODE = 'P2007', MESSAGE = 'Tournament has left registration';
    END IF;
    IF p_approve AND
        (SELECT count(*) FROM tournament_applications WHERE tournament_id = tournament.id AND status = 'APPROVED')
        >= tournament.max_participants THEN
        RAISE EXCEPTION USING ERRCODE = 'P2006', MESSAGE = 'Participants limit exceeded';
    END IF;
    UPDATE tournament_applications
    SET status = CASE WHEN p_approve THEN 'APPROVED' ELSE 'REJECTED' END::enum_status_applications
    WHERE id = p_app_id;
END;
$$;;

CREATE OR REPLACE PROCEDURE set_tournament_status(p_tid INT, p_new enum_status_tournaments)
LANGUAGE plpgsql AS $$
DECLARE
    current_status enum_status_tournaments;
BEGIN
    SELECT status INTO current_status FROM tournaments WHERE id = p_tid FOR UPDATE;
    IF NOT FOUND THEN RAISE EXCEPTION USING ERRCODE = 'P1001', MESSAGE = 'Tournament not found'; END IF;
    IF p_new IS NULL THEN RAISE EXCEPTION USING ERRCODE = 'P1003', MESSAGE = 'Status required'; END IF;
    IF NOT ((current_status = 'DRAFT' AND p_new IN ('REGISTRATION', 'CANCELLED'))
        OR (current_status = 'REGISTRATION' AND p_new IN ('ONGOING', 'CANCELLED'))
        OR (current_status = 'ONGOING' AND p_new = 'FINISHED')) THEN
        RAISE EXCEPTION USING ERRCODE = 'P1002', MESSAGE = 'Invalid tournament status transition';
    END IF;
    IF p_new = 'ONGOING' AND
        (SELECT count(*) FROM tournament_applications WHERE tournament_id = p_tid AND status = 'APPROVED') < 2 THEN
        RAISE EXCEPTION USING ERRCODE = 'P2009', MESSAGE = 'At least two approved participants required';
    END IF;
    UPDATE tournaments SET status = p_new WHERE id = p_tid;
END;
$$;;
