package ru.ithub.app;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

@RestController
public class LessonController {

    private static final Logger log = LoggerFactory.getLogger(LessonController.class);
    private static final String CACHE_KEY = "lessons:all";

    private static final RowMapper<Lesson> ROW = (rs, n) -> new Lesson(
            rs.getLong("id"), rs.getLong("learner_id"),
            rs.getString("subject"), rs.getString("tutor"), rs.getInt("minutes"),
            rs.getBoolean("paid"));

    private final JdbcTemplate db;
    private final StringRedisTemplate redis;
    private final ObjectMapper json;
    private final RestClient people;
    private final RestClient notify;

    public LessonController(JdbcTemplate db, StringRedisTemplate redis, ObjectMapper json,
                            @Value("${app.people-url}") String peopleUrl,
                            @Value("${app.notify-url}") String notifyUrl) {
        this.db = db;
        this.redis = redis;
        this.json = json;
        this.people = RestClient.create(peopleUrl);
        this.notify = RestClient.create(notifyUrl);
    }

    @GetMapping("/health")
    public Map<String, String> health() {
        return Map.of("status", "ok", "service", "lessons-service");
    }

    @GetMapping("/lessons")
    public ResponseEntity<List<Lesson>> all() throws Exception {
        String cached = redis.opsForValue().get(CACHE_KEY);
        if (cached != null) {
            List<Lesson> list = json.readValue(cached, new TypeReference<List<Lesson>>() {});
            return ResponseEntity.ok().header("X-Cache", "HIT").body(list);
        }
        List<Lesson> list = db.query("SELECT * FROM lessons ORDER BY id", ROW);
        redis.opsForValue().set(CACHE_KEY, json.writeValueAsString(list), Duration.ofSeconds(30));
        return ResponseEntity.ok().header("X-Cache", "MISS").body(list);
    }

    @GetMapping("/lessons/{id}")
    public ResponseEntity<Lesson> one(@PathVariable("id") long id) {
        List<Lesson> found = db.query("SELECT * FROM lessons WHERE id = ?", ROW, id);
        if (found.isEmpty()) {
            return ResponseEntity.notFound().build();
        }
        return ResponseEntity.ok(found.get(0));
    }

    @PostMapping("/lessons")
    public ResponseEntity<?> create(@RequestBody LessonInput in) {
        if (in.subject() == null || in.subject().isBlank()) {
            return ResponseEntity.badRequest().body(Map.of("error", "subject обязателен"));
        }
        try {
            people.get().uri("/learners/{id}", in.learnerId()).retrieve().toBodilessEntity();
        } catch (HttpClientErrorException.NotFound e) {
            return ResponseEntity.badRequest().body(Map.of("error", "ученик не найден: " + in.learnerId()));
        } catch (RestClientException e) {
            log.error("Сервис learners-service недоступен: {}", e.getMessage());
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                    .body(Map.of("error", "learners-service недоступен"));
        }
        Long id = db.queryForObject(
                "INSERT INTO lessons (learner_id, subject, tutor, minutes, paid) VALUES (?, ?, ?, ?, ?) RETURNING id",
                Long.class, in.learnerId(), in.subject(), in.tutor(), in.minutes(), in.paid());
        redis.delete(CACHE_KEY);
        sendNotification("Новая запись - занятие #" + id + ": " + in.subject() + " (ученик id=" + in.learnerId() + ")");
        log.info("Сохранено: занятие, id={}", id);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(new Lesson(id, in.learnerId(), in.subject(), in.tutor(), in.minutes(), in.paid()));
    }

    @PutMapping("/lessons/{id}")
    public ResponseEntity<?> update(@PathVariable("id") long id, @RequestBody LessonInput in) {
        int rows = db.update("UPDATE lessons SET learner_id = ?, subject = ?, tutor = ?, minutes = ?, paid = ? WHERE id = ?",
                in.learnerId(), in.subject(), in.tutor(), in.minutes(), in.paid(), id);
        if (rows == 0) {
            return ResponseEntity.notFound().build();
        }
        redis.delete(CACHE_KEY);
        return ResponseEntity.ok(new Lesson(id, in.learnerId(), in.subject(), in.tutor(), in.minutes(), in.paid()));
    }

    @DeleteMapping("/lessons/{id}")
    public ResponseEntity<Void> delete(@PathVariable("id") long id) {
        int rows = db.update("DELETE FROM lessons WHERE id = ?", id);
        if (rows == 0) {
            return ResponseEntity.notFound().build();
        }
        redis.delete(CACHE_KEY);
        sendNotification("Удалено: занятие #" + id);
        return ResponseEntity.noContent().build();
    }

    private void sendNotification(String text) {
        try {
            notify.post().uri("/notify")
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of("message", text))
                    .retrieve()
                    .toBodilessEntity();
        } catch (RestClientException e) {
            log.warn("Уведомление не отправлено: {}", e.getMessage());
        }
    }
}
