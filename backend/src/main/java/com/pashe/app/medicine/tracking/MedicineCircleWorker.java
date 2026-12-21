
package com.pashe.app.medicine.tracking;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "pashe.medicine.circle-alerts-enabled", havingValue = "true", matchIfMissing = true)
class MedicineCircleWorker {
    private static final Logger log = LoggerFactory.getLogger(MedicineCircleWorker.class);
    private final MedicineCircleRepository repository;
    private final MedicineCircleService service;

    MedicineCircleWorker(MedicineCircleRepository repository, MedicineCircleService service) {
        this.repository = repository;
        this.service = service;
    }

    @Scheduled(fixedDelayString = "${pashe.medicine.circle-alert-interval-ms:60000}", initialDelay = 60000)
    void scan() {
        for (var userId : repository.monitoredUsers()) {
            try {
                service.scan(userId);
            } catch (RuntimeException error) {
                log.warn("Medicine Circle alert scan failed and will retry");
            }
        }
    }
}
