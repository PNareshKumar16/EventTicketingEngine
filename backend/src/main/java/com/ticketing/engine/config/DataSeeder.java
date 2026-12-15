package com.ticketing.engine.config;

import com.ticketing.engine.dto.CreateEventRequest;
import com.ticketing.engine.model.Role;
import com.ticketing.engine.model.User;
import com.ticketing.engine.repository.EventRepository;
import com.ticketing.engine.repository.UserRepository;
import com.ticketing.engine.service.EventService;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

@Component
@Profile("!test")
public class DataSeeder implements CommandLineRunner {

    private final UserRepository userRepository;
    private final EventRepository eventRepository;
    private final EventService eventService;
    private final PasswordEncoder passwordEncoder;

    public DataSeeder(
        UserRepository userRepository,
        EventRepository eventRepository,
        EventService eventService,
        PasswordEncoder passwordEncoder
    ) {
        this.userRepository = userRepository;
        this.eventRepository = eventRepository;
        this.eventService = eventService;
        this.passwordEncoder = passwordEncoder;
    }

    @Override
    public void run(String... args) {
        seedUsers();
        seedEvents();
    }

    private void seedUsers() {
        if (!userRepository.existsByEmail("admin@ticketing.com")) {
            userRepository.save(new User(
                "Alex Morgan (Admin)",
                "admin@ticketing.com",
                passwordEncoder.encode("admin123"),
                Role.ROLE_ADMIN
            ));
        }

        if (!userRepository.existsByEmail("user@ticketing.com")) {
            userRepository.save(new User(
                "Jordan Lee",
                "user@ticketing.com",
                passwordEncoder.encode("user123"),
                Role.ROLE_USER
            ));
        }
    }

    private void seedEvents() {
        if (eventRepository.count() > 0) {
            return;
        }

        Instant now = Instant.now();

        eventService.createEvent(new CreateEventRequest(
            "Neon Horizon World Tour — VIP Floor Drop",
            "Madison Square Garden, New York",
            now.plus(14, ChronoUnit.DAYS),
            40,
            new BigDecimal("189.00"),
            now.minus(10, ChronoUnit.MINUTES)
        ));

        eventService.createEvent(new CreateEventRequest(
            "CloudScale Summit 2027 — Keynote & Systems Lab",
            "Moscone West Arena, San Francisco",
            now.plus(30, ChronoUnit.DAYS),
            40,
            new BigDecimal("249.00"),
            now.minus(5, ChronoUnit.MINUTES)
        ));
    }
}
