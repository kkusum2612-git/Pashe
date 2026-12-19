
package com.pashe.app.medicine.pharmacy;

import com.pashe.app.medicine.catalog.MedicineCatalogService;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.*;

import static com.pashe.app.medicine.pharmacy.PharmacyOperationsDtos.*;

@Service
class PharmacyOperationsService {
    private final PharmacyOperationsRepository repository;
    private final MedicineCatalogService catalog;
    private final UrgentMedicineRepository urgent;
    private final Clock clock;
    private final boolean allowDemo;

    PharmacyOperationsService(PharmacyOperationsRepository repository, MedicineCatalogService catalog,
                              UrgentMedicineRepository urgent, Clock clock, Environment environment) {
        this.repository = repository;
        this.catalog = catalog;
        this.urgent = urgent;
        this.clock = clock;
        this.allowDemo = environment.acceptsProfiles(Profiles.of("dev"));
    }

    Hours hours(UUID owner) {
        var shop = own(owner, false);
        return hours(shop, repository.hours(shop.id()));
    }

    @Transactional
    public Hours saveHours(UUID owner, HoursRequest request) {
        var shop = own(owner, true);
        Set<Integer> weekdays = new HashSet<>();
        for (var day : request.hours()) {
            if (!weekdays.add(day.weekday()) || day.opensAt().equals(day.closesAt())) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Use one time range per open weekday");
            }
        }
        repository.replaceHours(shop.id(), request.hours());
        return hours(shop, repository.hours(shop.id()));
    }

    @Transactional
    public Hours override(UUID owner, OverrideRequest request) {
        var shop = own(owner, true);
        var now = clock.instant();
        OffsetDateTime until = switch (request.mode()) {
            case NORMAL -> null;
            case LATE -> PharmacyHours.nextMorning(now);
            case CLOSED -> request.until();
        };
        if (until != null && !until.toInstant().isAfter(now)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Reopening time must be in the future");
        }
        repository.override(shop.id(), request.mode(), until);
        return hours(owner);
    }

    List<Stock> ownStock(UUID owner, String query) {
        return repository.stock(own(owner, false).id(), search(query));
    }

    @Transactional
    public void stock(UUID owner, UUID medicineId, StockInput request) {
        var shop = own(owner, true);
        catalog.getById(medicineId);
        repository.stock(shop.id(), medicineId, request);
    }

    List<Shop> directory(String query) {
        return repository.directory(search(query), allowDemo).stream().map(shop -> {
            var opening = hours(shop, repository.hours(shop.id())).opening();
            return new Shop(shop.id(), shop.name(), shop.address(), shop.phone(), shop.latitude(),
                shop.longitude(), shop.discountPercent(), shop.demo(), opening,
                urgent.replyPercentage(shop.id(), clock.instant().atOffset(ZoneOffset.UTC).minusDays(30)));
        }).sorted(Comparator.comparing((Shop shop) -> !shop.opening().open()).thenComparing(Shop::shopName)).toList();
    }

    List<PublicStock> publicStock(UUID pharmacy, String query) {
        var shop = repository.published(pharmacy, allowDemo).orElseThrow(this::notFound);
        var now = clock.instant();
        return repository.stock(shop.id(), search(query)).stream().map(item -> {
            boolean stale = !item.updatedAt().toInstant().isAfter(now.minus(Duration.ofDays(7)));
            var state = stale ? PublicStockState.UNCONFIRMED : PublicStockState.valueOf(item.status().name());
            var estimatedPrice = item.priceOverride() == null
                ? item.mrp().multiply(BigDecimal.ONE.subtract(shop.discountPercent().movePointLeft(2)))
                    .setScale(2, RoundingMode.HALF_UP)
                : item.priceOverride();
            return new PublicStock(item.medicineId(), item.medicineName(), state, estimatedPrice, item.updatedAt());
        }).toList();
    }

    private Hours hours(PharmacyOperationsRepository.ShopRow shop, List<WeeklyHour> weekly) {
        var now = clock.instant();
        boolean expired = shop.until() != null && !shop.until().toInstant().isAfter(now);
        var mode = expired ? OverrideMode.NORMAL : shop.mode();
        var until = expired ? null : shop.until();
        return new Hours(weekly, mode, until, PharmacyHours.at(weekly, mode, until, now));
    }

    private PharmacyOperationsRepository.ShopRow own(UUID owner, boolean lock) {
        return repository.own(owner, lock).orElseThrow(this::notFound);
    }

    private String search(String query) {
        if (query.length() > 100) throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        return query.strip();
    }

    private ResponseStatusException notFound() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND);
    }
}
