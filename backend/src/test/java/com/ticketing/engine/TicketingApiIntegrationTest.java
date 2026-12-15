package com.ticketing.engine;

import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ticketing.engine.model.Role;
import com.ticketing.engine.model.User;
import com.ticketing.engine.repository.BookingRepository;
import com.ticketing.engine.repository.EventRepository;
import com.ticketing.engine.repository.SeatRepository;
import com.ticketing.engine.repository.UserRepository;
import com.ticketing.engine.service.InMemorySeatLockProvider;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class TicketingApiIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private BookingRepository bookingRepository;

    @Autowired
    private SeatRepository seatRepository;

    @Autowired
    private EventRepository eventRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private InMemorySeatLockProvider lockProvider;

    @BeforeEach
    void cleanDb() {
        bookingRepository.deleteAll();
        seatRepository.deleteAll();
        eventRepository.deleteAll();
        userRepository.deleteAll();
        lockProvider.clearAll();
    }

    @Test
    void fullEndToEndFlow_authRoleLockConflictCheckoutIdempotencyAndRelease() throws Exception {
        // 1. Seed an admin account and register a normal user via API
        userRepository.save(new User(
            "Admin User",
            "admin@ticketing.com",
            passwordEncoder.encode("admin123"),
            Role.ROLE_ADMIN
        ));

        MvcResult regUser1 = mockMvc.perform(post("/api/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of(
                    "name", "Alice",
                    "email", "alice@example.com",
                    "password", "secret123"
                ))))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.role", is("ROLE_USER")))
            .andReturn();

        String user1Token = objectMapper.readTree(regUser1.getResponse().getContentAsString()).get("token").asText();

        MvcResult regUser2 = mockMvc.perform(post("/api/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of(
                    "name", "Bob",
                    "email", "bob@example.com",
                    "password", "secret123"
                ))))
            .andExpect(status().isCreated())
            .andReturn();

        String user2Token = objectMapper.readTree(regUser2.getResponse().getContentAsString()).get("token").asText();

        MvcResult adminLogin = mockMvc.perform(post("/api/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of(
                    "email", "admin@ticketing.com",
                    "password", "admin123"
                ))))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.role", is("ROLE_ADMIN")))
            .andReturn();

        String adminToken = objectMapper.readTree(adminLogin.getResponse().getContentAsString()).get("token").asText();

        // 2. Non-admin cannot create an event
        String createEventPayload = objectMapper.writeValueAsString(Map.of(
            "title", "Integration Rock Fest",
            "venue", "Red Rocks",
            "eventDate", Instant.now().plus(10, ChronoUnit.DAYS).toString(),
            "saleStartTime", Instant.now().minus(1, ChronoUnit.MINUTES).toString(),
            "totalSeats", 12,
            "ticketPrice", new BigDecimal("125.00")
        ));

        mockMvc.perform(post("/api/admin/events")
                .header("Authorization", "Bearer " + user1Token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(createEventPayload))
            .andExpect(status().isForbidden());

        // 3. Admin creates event and generates 12 seats (A1-A10, B1-B2)
        MvcResult createResp = mockMvc.perform(post("/api/admin/events")
                .header("Authorization", "Bearer " + adminToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(createEventPayload))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.availableSeats", is(12)))
            .andReturn();

        long eventId = objectMapper.readTree(createResp.getResponse().getContentAsString()).get("id").asLong();

        // 4. Fetch seats and verify 12 seats exist
        MvcResult seatsResp = mockMvc.perform(get("/api/events/{id}/seats", eventId)
                .header("Authorization", "Bearer " + user1Token))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.seats", hasSize(12)))
            .andReturn();

        JsonNode seatsNode = objectMapper.readTree(seatsResp.getResponse().getContentAsString()).get("seats");
        long seat1Id = seatsNode.get(0).get("id").asLong();
        long seat2Id = seatsNode.get(1).get("id").asLong();

        // 5. User 1 locks seat 1; User 2 receives 409 Conflict
        mockMvc.perform(post("/api/seats/{seatId}/lock", seat1Id)
                .header("Authorization", "Bearer " + user1Token))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.status", is("LOCKED")))
            .andExpect(jsonPath("$.ttlSeconds", is(600)));

        mockMvc.perform(post("/api/seats/{seatId}/lock", seat1Id)
                .header("Authorization", "Bearer " + user2Token))
            .andExpect(status().isConflict());

        // 6. Checkout without Idempotency-Key returns 400; with Idempotency-Key returns 201 and is idempotent
        mockMvc.perform(post("/api/bookings/checkout")
                .header("Authorization", "Bearer " + user1Token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of("seatId", seat1Id))))
            .andExpect(status().isBadRequest());

        String idempotencyKey = UUID.randomUUID().toString();
        MvcResult firstCheckout = mockMvc.perform(post("/api/bookings/checkout")
                .header("Authorization", "Bearer " + user1Token)
                .header("Idempotency-Key", idempotencyKey)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of("seatId", seat1Id))))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.status", is("CONFIRMED")))
            .andReturn();

        long bookingId = objectMapper.readTree(firstCheckout.getResponse().getContentAsString()).get("id").asLong();

        // Retry with same Idempotency-Key returns exact same booking ID
        mockMvc.perform(post("/api/bookings/checkout")
                .header("Authorization", "Bearer " + user1Token)
                .header("Idempotency-Key", idempotencyKey)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of("seatId", seat1Id))))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.id", is((int) bookingId)));

        // 7. User 1 locks seat 2, manually releases it via DELETE, and User 2 can lock it
        mockMvc.perform(post("/api/seats/{seatId}/lock", seat2Id)
                .header("Authorization", "Bearer " + user1Token))
            .andExpect(status().isOk());

        mockMvc.perform(delete("/api/seats/{seatId}/lock", seat2Id)
                .header("Authorization", "Bearer " + user1Token))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.released", is(true)));

        mockMvc.perform(post("/api/seats/{seatId}/lock", seat2Id)
                .header("Authorization", "Bearer " + user2Token))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.status", is("LOCKED")));

        // 8. User 1 sees 1 confirmed booking in /api/bookings/my
        mockMvc.perform(get("/api/bookings/my")
                .header("Authorization", "Bearer " + user1Token))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$", hasSize(1)))
            .andExpect(jsonPath("$[0].seatNumber", is("A1")));
    }
}
