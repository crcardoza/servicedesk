package dev.crcardoza.desk;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
class Cleanup {
    private final JdbcTemplate db;

    Cleanup(JdbcTemplate db) { this.db = db; }

    @Scheduled(fixedDelay = 60000)
    public void expire() {
        db.update("DELETE FROM desk_visitors WHERE expires_at <= ?",System.currentTimeMillis());
    }
}
