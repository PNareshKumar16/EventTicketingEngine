package com.ticketing.engine.repository;

import com.ticketing.engine.model.Event;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface EventRepository extends JpaRepository<Event, Long> {

    List<Event> findAllByOrderBySaleStartTimeAsc();
}
