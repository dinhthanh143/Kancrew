package com.kancrew.notifications.email;

import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Slf4j
@Component
public class OverdueTaskDigestScheduler {

    private final OverdueTaskDigestService overdueTaskDigestService;

    public OverdueTaskDigestScheduler(OverdueTaskDigestService overdueTaskDigestService) {
        this.overdueTaskDigestService = overdueTaskDigestService;
    }

    @Scheduled(cron = "${kancrew.mail.overdue-digest-cron:0 30 8 * * MON-FRI}", zone = "Asia/Ho_Chi_Minh")
    public void runMorningOverdueDigests() {
        try {
            int sentCount = overdueTaskDigestService.sendDailyOverdueDigests();
            log.info("Overdue task digest scheduler completed emailsSent={}", sentCount);
        } catch (Exception ex) {
            log.warn("Overdue task digest scheduler encountered error reason={}", ex.getMessage());
        }
    }
}
