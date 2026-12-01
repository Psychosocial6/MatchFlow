package ru.matchflow.exceptions;

import org.hibernate.exception.ConstraintViolationException;
import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import ru.matchflow.exceptions.custom.NotFoundException;
import java.sql.SQLException;
import java.util.stream.Collectors;

@RestControllerAdvice
public class DatabaseExceptionHandler {
    @ExceptionHandler(NotFoundException.class)
    ProblemDetail handleNotFound(NotFoundException failure) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, failure.getMessage());
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    ProblemDetail handleInvalidBody(MethodArgumentNotValidException failure) {
        String detail = failure.getBindingResult().getFieldErrors().stream()
                .map(error -> error.getField() + ": " + error.getDefaultMessage())
                .distinct().collect(Collectors.joining("; "));
        return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, detail);
    }

    @ExceptionHandler(jakarta.validation.ConstraintViolationException.class)
    ProblemDetail handleInvalidParameters(jakarta.validation.ConstraintViolationException failure) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST,
                failure.getConstraintViolations().stream().map(violation -> violation.getMessage())
                        .distinct().collect(Collectors.joining("; ")));
    }

    @ExceptionHandler(DataAccessException.class)
    ProblemDetail handleDatabaseFailure(DataAccessException failure) {
        String constraint = null;
        String state = null;
        for (Throwable cause = failure; cause != null; cause = cause.getCause()) {
            if (cause instanceof ConstraintViolationException violation) constraint = violation.getConstraintName();
            if (cause instanceof SQLException sqlFailure && sqlFailure.getSQLState() != null) state = sqlFailure.getSQLState();
        }
        if (constraint != null) {
            ProblemDetail known = switch (constraint) {
                case "users_username_key", "users_email_key" -> conflict("Username or email already exists");
                case "users_vk_id_key" -> conflict("This VK ID is already linked");
                case "chk_users_email_format" -> badRequest("Invalid email address");
                case "teams_name_key" -> conflict("Team name already exists");
                case "teams_tag_key" -> conflict("Team tag already exists");
                case "fk_tournaments_sport" -> notFound("Sport not found");
                case "fk_tournaments_admin", "fk_teams_captain" ->
                        ProblemDetail.forStatusAndDetail(HttpStatus.UNAUTHORIZED, "Account no longer exists");
                case "chk_tournaments_dates_timeline" -> badRequest("Invalid tournament dates");
                case "chk_tournaments_min_participants" -> badRequest("Capacity must be at least two");
                case "chk_ta_participant_xor" -> badRequest("Specify exactly one participant");
                default -> null;
            };
            if (known != null) return known;
        }
        if (state == null) throw failure;
        return switch (state) {
            case "P1001" -> notFound("Tournament not found");
            case "P2004" -> notFound("Application not found");
            case "P1002" -> conflict("This tournament status transition is not allowed");
            case "P1003", "P2003" -> badRequest("A required value is missing or invalid");
            case "P2001" -> conflict("Registration is closed or has not started yet");
            case "P2002" -> badRequest("Participant type does not match this tournament");
            case "P2005" -> conflict("Application was already moderated");
            case "P2006" -> conflict("Participants limit exceeded");
            case "P2007" -> conflict("Applications cannot be moderated after the tournament starts");
            case "P2008" -> badRequest("New applications must be pending");
            case "P2009" -> conflict("At least two approved participants are required to start");
            case "P2011" -> conflict("This participant has already applied to the tournament");
            case "P2012" -> conflict("The next slot in the bracket is occupied or invalid");
            case "23505" -> conflict("A record with these values already exists");
            case "23503" -> conflict("Referenced data changed; reload and try again");
            case "23514", "23502" -> badRequest("A required value is missing or violates a data constraint");
            case "40P01", "40001", "55P03" -> conflict("Concurrent change; reload and try again");
            default -> throw failure;
        };
    }

    private ProblemDetail conflict(String detail) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, detail);
    }

    private ProblemDetail badRequest(String detail) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, detail);
    }

    private ProblemDetail notFound(String detail) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, detail);
    }
}
