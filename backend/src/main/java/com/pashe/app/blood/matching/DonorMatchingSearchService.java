package com.pashe.app.blood.matching;

import com.pashe.app.blood.request.BloodRequestRepository;
import java.time.OffsetDateTime;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Process one due request atomically: persist alerts and advance its search deadline together. */
@Service
public class DonorMatchingSearchService {
    private final BloodRequestRepository requests;
    private final DonorMatchingService matching;
    private final DonorAlertRepository alerts;
    private final long intervalSeconds;

    public DonorMatchingSearchService(BloodRequestRepository requests, DonorMatchingService matching,
            DonorAlertRepository alerts,
            @Value("${PASHE_BLOOD_MATCHING_INTERVAL_SECONDS:300}") long intervalSeconds) {
        if (intervalSeconds <= 0) throw new IllegalArgumentException("Search interval must be positive");
        this.requests = requests;
        this.matching = matching;
        this.alerts = alerts;
        this.intervalSeconds = intervalSeconds;
    }

    @Transactional
    public int searchDueRequest(UUID requestId, OffsetDateTime now) {
        var work = requests.lockDueMatchingRequest(requestId, now).orElse(null);
        if (work == null || !matching.needsMoreDonors(work.request(), now)) return 0;

        var policy = matching.policy();
        // Clamp persisted stages if the deployment has shortened the configured radius list.
        int stage = Math.min(work.stage(), policy.radiiKm().size() - 1);
        int inserted = 0;
        for (var candidate : matching.findMatches(work.request(), stage, now)) {
            if (alerts.insertIfAbsent(requestId, candidate, now)) inserted++;
        }
        // Repeat the largest radius to catch newly available donors until the request closes.
        int nextStage = policy.canExpand(stage) ? stage + 1 : stage;
        requests.scheduleNextMatchingSearch(requestId, nextStage, now.plusSeconds(intervalSeconds));
        return inserted;
    }
}
