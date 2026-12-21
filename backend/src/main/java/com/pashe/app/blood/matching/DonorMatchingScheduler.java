package com.pashe.app.blood.matching;

import com.pashe.app.blood.request.BloodRequestRepository;
import java.time.OffsetDateTime;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class DonorMatchingScheduler {
    private static final Logger log = LoggerFactory.getLogger(DonorMatchingScheduler.class);
    private static final int BATCH_SIZE = 100;
    private final BloodRequestRepository requests;
    private final DonorMatchingSearchService search;

    public DonorMatchingScheduler(BloodRequestRepository requests, DonorMatchingSearchService search) {
        this.requests = requests;
        this.search = search;
    }

    @Scheduled(fixedDelayString = "${PASHE_BLOOD_MATCHING_POLL_MS:10000}",
            initialDelayString = "${PASHE_BLOOD_MATCHING_POLL_MS:10000}")
    public void searchDueRequests() {
        for (var id : requests.findDueMatchingRequests(OffsetDateTime.now(), BATCH_SIZE)) {
            try {
                // Each invocation uses its own transaction through the service proxy.
                search.searchDueRequest(id, OffsetDateTime.now());
            } catch (RuntimeException ex) {
                log.warn("Blood matching search failed for request {}; will retry", id, ex);
            }
        }
    }
}
