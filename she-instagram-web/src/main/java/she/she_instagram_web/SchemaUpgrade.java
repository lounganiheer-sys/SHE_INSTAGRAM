package she.she_instagram_web;

import javax.sql.DataSource;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.annotation.Order;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.springframework.stereotype.Component;

@Order(0)
@Component
@ConditionalOnProperty(name = "she.migrate", havingValue = "true")
class SchemaUpgrade implements ApplicationRunner {
    private final JdbcTemplate db;
    private final DataSource source;

    SchemaUpgrade(JdbcTemplate db, DataSource source) {
        this.db = db;
        this.source = source;
    }

    @Override
    public void run(ApplicationArguments args) {
        db.execute("CREATE TABLE IF NOT EXISTS web_schema_migrations (version INT PRIMARY KEY, applied_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP)");
        if (!Boolean.TRUE.equals(db.queryForObject("SELECT EXISTS(SELECT 1 FROM web_schema_migrations WHERE version=1)", Boolean.class))) {
            new ResourceDatabasePopulator(new ClassPathResource("migrations/001-enhancements.sql")).execute(source);
            db.update("INSERT IGNORE INTO web_schema_migrations(version) VALUES (1)");
        }
    }
}
