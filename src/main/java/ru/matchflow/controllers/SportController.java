package ru.matchflow.controllers;

import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Sort;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import ru.matchflow.dto.SportResponse;
import ru.matchflow.repositories.SportRepository;
import java.util.List;

@RestController
@RequestMapping("/api/sports")
@RequiredArgsConstructor
public class SportController {
    private final SportRepository sportRepository;

    @GetMapping
    public List<SportResponse> getSports() {
        return sportRepository.findAll(Sort.by("name")).stream().map(SportResponse::from).toList();
    }
}