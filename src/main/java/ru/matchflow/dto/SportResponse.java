package ru.matchflow.dto;

import ru.matchflow.entities.Sport;

public record SportResponse(int id, String name, boolean cybersport, boolean supportsFaceit) {
    public static SportResponse from(Sport sport) {
        return new SportResponse(sport.getId(), sport.getName(), sport.isCybersport(), sport.isSupportsFaceit());
    }
}
