package com.solarvision.backend;

import com.solarvision.backend.demo.DemoDataSeeder;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Starts the whole app against a real PostgreSQL (Testcontainers) with the demo seeder switched on,
 * then checks the data and that a second run adds nothing.
 */
@Import(TestcontainersConfiguration.class)
@SpringBootTest(properties = {
    "app.demo.enabled=true",
    "app.demo.password=test-only-demo-password",
    "app.simulator.enabled=false"
})
class DemoDataSeederTest {

    @Autowired
    private DemoDataSeeder seeder;

    @Autowired
    private JdbcTemplate jdbc;

    private long count(String sql) {
        Long value = jdbc.queryForObject(sql, Long.class);
        return value != null ? value : 0;
    }

    private long demoEquipment() {
        return count("""
                SELECT COUNT(*) FROM equipment e
                JOIN sites s ON s.id = e.site_id
                JOIN projects p ON p.id = s.project_id
                JOIN organizations o ON o.id = p.organization_id
                WHERE o.name = 'SolarVision Energy (Demo)'
                """);
    }

    @Test
    void createsTheDemoDataOnce_andASecondRunAddsNothing() throws Exception {
        // the seeder already ran when the app started
        assertThat(count("SELECT COUNT(*) FROM organizations WHERE name = 'SolarVision Energy (Demo)'")).isEqualTo(1);
        assertThat(count("SELECT COUNT(*) FROM users WHERE email LIKE 'demo.%@example.com'")).isEqualTo(4);
        assertThat(demoEquipment()).isEqualTo(37);
        assertThat(count("SELECT COUNT(*) FROM sensor_readings")).isGreaterThanOrEqualTo(30L * 96 * 7);
        assertThat(count("SELECT COUNT(*) FROM alerts")).isEqualTo(5);
        assertThat(count("SELECT COUNT(*) FROM inspections")).isEqualTo(6);

        long readingsBefore = count("SELECT COUNT(*) FROM sensor_readings");

        // running it again must not create anything
        seeder.run(null);

        assertThat(count("SELECT COUNT(*) FROM organizations WHERE name = 'SolarVision Energy (Demo)'")).isEqualTo(1);
        assertThat(demoEquipment()).isEqualTo(37);
        assertThat(count("SELECT COUNT(*) FROM sensor_readings")).isEqualTo(readingsBefore);
    }

    // ---------- nightly demo reset ----------

    @Autowired
    private DemoDataSeeder resetSeeder;

    @Autowired
    private JdbcTemplate resetJdbc;

    private int countRows(String sql, Object... args) {
        Integer count = resetJdbc.queryForObject(sql, Integer.class, args);
        return count == null ? 0 : count;
    }

    private long demoOrganizationId() {
        return resetJdbc.queryForObject("SELECT id FROM organizations WHERE name = ?",
            Long.class, DemoDataSeeder.DEMO_ORGANIZATION);
    }

    @Test
    void reset_restoresTheDemo_andRemovesWhatVisitorsChanged() {
        long org = demoOrganizationId();
        // a visitor "breaks" the demo
        resetJdbc.update("INSERT INTO projects (organization_id, name, status) VALUES (?, 'Visitor test project', 'PLANNED')", org);
        resetJdbc.update("UPDATE users SET status = 'INACTIVE', first_name = 'Changed' WHERE email = ?",
            DemoDataSeeder.MANAGER_EMAIL);
        resetJdbc.update("UPDATE alerts SET status = 'RESOLVED'");

        resetSeeder.reset();

        assertThat(countRows("SELECT COUNT(*) FROM projects WHERE organization_id = ?", org)).isEqualTo(3);
        assertThat(countRows("SELECT COUNT(*) FROM projects WHERE name = 'Visitor test project'")).isZero();
        assertThat(resetJdbc.queryForObject("SELECT status || ' ' || first_name FROM users WHERE email = ?",
            String.class, DemoDataSeeder.MANAGER_EMAIL)).isEqualTo("ACTIVE Nimal");
        assertThat(countRows("SELECT COUNT(*) FROM users WHERE email LIKE 'demo.%@example.com'")).isEqualTo(4);
        assertThat(countRows("SELECT COUNT(*) FROM alerts WHERE status <> 'RESOLVED'")).isEqualTo(3);
        assertThat(countRows("SELECT COUNT(*) FROM sensor_readings")).isPositive();
    }

    @Test
    void reset_neverTouchesUsersThatAreNotDemoAccounts() {
        long org = demoOrganizationId();
        resetJdbc.update("""
                INSERT INTO users (organization_id, first_name, last_name, email, password_hash)
                VALUES (?, 'Real', 'Admin', 'real.admin@company.lk', 'not-a-real-hash')
                """, org);

        resetSeeder.reset();

        assertThat(resetJdbc.queryForObject("SELECT first_name FROM users WHERE email = 'real.admin@company.lk'",
            String.class)).isEqualTo("Real");
    }
}
