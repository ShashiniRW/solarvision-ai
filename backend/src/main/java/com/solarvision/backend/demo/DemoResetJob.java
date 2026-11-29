package com.solarvision.backend.demo;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Restores the public demo to a fresh state every night, so visitors always find a clean,
 * working demo with recent readings. Only exists when app.demo.enabled=true.
 * The schedule uses Colombo time explicitly (the server runs in UTC).
 * Set app.demo.reset-cron to "-" to switch the nightly reset off.
 */
@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "app.demo.enabled", havingValue = "true")
public class DemoResetJob {

    private final DemoDataSeeder demoDataSeeder;

    @Scheduled(cron = "${app.demo.reset-cron:0 0 3 * * *}", zone = "Asia/Colombo")
    public void resetNightly() {
        try {
            demoDataSeeder.reset();
        } catch (RuntimeException ex) {
            // one failed night must not stop the scheduler: tomorrow's run tries again
            log.error("Nightly demo reset failed", ex);
        }
    }
}
