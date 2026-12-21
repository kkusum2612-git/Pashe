
package com.pashe.app.medicine.pharmacy;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.ZoneOffset;

@Component
@ConditionalOnProperty(name = "pashe.medicine.urgent-worker-enabled", havingValue = "true", matchIfMissing = true)
class UrgentMedicineWorker {
    private static final Logger log = LoggerFactory.getLogger(UrgentMedicineWorker.class);
    private final UrgentMedicineRepository repository;
    private final UrgentMedicineService service;
    private final Clock clock;

    UrgentMedicineWorker(UrgentMedicineRepository repository, UrgentMedicineService service, Clock clock) {
        this.repository = repository;
        this.service = service;
        this.clock = clock;
    }

    @Scheduled(fixedDelayString = "${pashe.medicine.urgent-scan-ms:15000}", initialDelay = 15000)
    void scan() {
        for (var id : repository.due(clock.instant().atOffset(ZoneOffset.UTC))) {
            try {
                service.tick(id);
            } catch (RuntimeException error) {
                log.warn("Urgent pharmacy request processing failed and will retry", error);
            }
        }
    }
}
