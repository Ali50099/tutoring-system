package ru.ithub.app;

import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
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

@RestController
public class LearnerController {

    private static final Logger log = LoggerFactory.getLogger(LearnerController.class);

    private static final RowMapper<Learner> ROW = (rs, n) -> new Learner(
            rs.getLong("id"), rs.getString("full_name"), rs.getString("phone"));

    private final JdbcTemplate db;

    public LearnerController(JdbcTemplate db) {
        this.db = db;
    }

    @GetMapping("/health")
    public Map<String, String> health() {
        return Map.of("status", "ok", "service", "learners-service");
    }

    @GetMapping("/learners")
    public List<Learner> all() {
        return db.query("SELECT * FROM learners ORDER BY id", ROW);
    }

    @GetMapping("/learners/{id}")
    public ResponseEntity<Learner> one(@PathVariable("id") long id) {
        List<Learner> found = db.query("SELECT * FROM learners WHERE id = ?", ROW, id);
        if (found.isEmpty()) {
            return ResponseEntity.notFound().build();
        }
        return ResponseEntity.ok(found.get(0));
    }

    @PostMapping("/learners")
    public ResponseEntity<?> create(@RequestBody LearnerInput in) {
        if (in.fullName() == null || in.fullName().isBlank()) {
            return ResponseEntity.badRequest().body(Map.of("error", "fullName обязателен"));
        }
        Long id = db.queryForObject(
                "INSERT INTO learners (full_name, phone) VALUES (?, ?) RETURNING id",
                Long.class, in.fullName(), in.phone());
        log.info("Сохранено: ученик, id={}", id);
        return ResponseEntity.status(HttpStatus.CREATED).body(new Learner(id, in.fullName(), in.phone()));
    }

    @PutMapping("/learners/{id}")
    public ResponseEntity<?> update(@PathVariable("id") long id, @RequestBody LearnerInput in) {
        int rows = db.update("UPDATE learners SET full_name = ?, phone = ? WHERE id = ?",
                in.fullName(), in.phone(), id);
        if (rows == 0) {
            return ResponseEntity.notFound().build();
        }
        return ResponseEntity.ok(new Learner(id, in.fullName(), in.phone()));
    }

    @DeleteMapping("/learners/{id}")
    public ResponseEntity<Void> delete(@PathVariable("id") long id) {
        int rows = db.update("DELETE FROM learners WHERE id = ?", id);
        if (rows == 0) {
            return ResponseEntity.notFound().build();
        }
        log.info("Удалено: ученик, id={}", id);
        return ResponseEntity.noContent().build();
    }
}
