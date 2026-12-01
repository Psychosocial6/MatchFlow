\set ON_ERROR_STOP on
-- This deletes all MatchFlow data in the selected database.
BEGIN;
DROP TABLE IF EXISTS tournament_results, match_protocols, match_games, matches,
    tournament_applications, referees, tournaments, team_members, teams, sports,
    password_reset_tokens, email_verification_tokens, users;
DO $$
BEGIN
    IF to_regtype('enum_status_tournaments') IS NOT NULL THEN
        DROP PROCEDURE IF EXISTS set_tournament_status(integer, enum_status_tournaments);
    END IF;
END;
$$;
DROP PROCEDURE IF EXISTS moderate_application(integer, boolean);
DROP PROCEDURE IF EXISTS register_application(integer, integer, integer);
DROP FUNCTION IF EXISTS fn_advance_bracket_winner();
DROP FUNCTION IF EXISTS fn_place_bracket_participant(integer, integer, smallint, integer);
DROP FUNCTION IF EXISTS fn_check_referee_jurisdiction();
DROP FUNCTION IF EXISTS fn_check_tournament_application();
DROP TYPE IF EXISTS enum_event_type, enum_status_game, enum_status_match, enum_status_applications,
    enum_status_tournaments, enum_format, enum_participation_type;
COMMIT;
