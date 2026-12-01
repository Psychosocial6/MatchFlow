package ru.matchflow.services;

import lombok.RequiredArgsConstructor;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;
import ru.matchflow.events.MatchChanged;

@Component
@RequiredArgsConstructor
public class MatchUpdates {
    private final SimpMessagingTemplate messages;

    @TransactionalEventListener
    public void changed(MatchChanged event) {
        messages.convertAndSend("/topic/tournaments/" + event.tournamentId(), "changed");
    }
}
