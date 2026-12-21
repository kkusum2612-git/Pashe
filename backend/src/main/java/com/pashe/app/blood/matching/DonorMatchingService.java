package com.pashe.app.blood.matching;

import com.pashe.app.blood.donor.DonorProfileRepository;
import com.pashe.app.blood.request.BloodRequest;
import java.time.OffsetDateTime;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/** Internal service for the upcoming persistent search/notification workflow. */
@Service
public class DonorMatchingService {
    private final DonorProfileRepository donors;
    private final BloodMatchingPolicy policy;
    private final DonorMatchingEngine engine;

    public DonorMatchingService(DonorProfileRepository donors,
            @Value("${PASHE_BLOOD_MATCHING_COOLDOWN_DAYS:120}") int cooldownDays,
            @Value("${PASHE_BLOOD_MATCHING_ALLOW_COMPATIBLE_GROUPS:true}") boolean allowCompatibleGroups,
            @Value("${PASHE_BLOOD_MATCHING_RADII_KM:5,10,20,50}") String radii,
            @Value("${PASHE_BLOOD_MATCHING_DATE_ZONE:Asia/Dhaka}") String dateZone) {
        this.donors = donors;
        this.policy = BloodMatchingPolicy.fromSettings(cooldownDays, allowCompatibleGroups, radii, dateZone);
        this.engine = new DonorMatchingEngine(policy);
    }

    public BloodMatchingPolicy policy() {
        return policy;
    }

    public boolean needsMoreDonors(BloodRequest request, OffsetDateTime now) {
        return engine.needsMoreDonors(request, now);
    }

    /** Recheck current donor eligibility, using the configured maximum radius. */
    public boolean eligibleToAccept(BloodRequest request, java.util.UUID donorId, OffsetDateTime now) {
        return donors.lockForMatchingResponse(donorId)
                .map(donor -> !engine.findMatches(request, List.of(donor),
                        policy.radiiKm().size() - 1, now).isEmpty())
                .orElse(false);
    }

    public List<DonorMatchingEngine.Match> findMatches(BloodRequest request, int stage, OffsetDateTime now) {
        policy.radiusAtStage(stage); // Fail fast on invalid search stages.
        if (!engine.canSearch(request, now)) return List.of();
        return engine.findMatches(request, donors.findAvailableForMatching(engine.lastDonationCutoff(now)),
                stage, now);
    }
}
