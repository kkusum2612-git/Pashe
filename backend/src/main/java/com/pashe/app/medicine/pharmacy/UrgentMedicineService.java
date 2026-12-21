
package com.pashe.app.medicine.pharmacy;

import com.pashe.app.ambulance.booking.service.BookingDistanceCalculator;
import com.pashe.app.medicine.catalog.MedicineCatalogItem;
import com.pashe.app.medicine.catalog.MedicineCatalogRepository;
import com.pashe.app.medicine.medication.UserMedicineRepository;
import com.pashe.app.medicine.pharmacy.PharmacyOperationsRepository.ShopRow;
import com.pashe.app.medicine.pharmacy.UrgentMedicineRepository.RequestRow;
import com.pashe.app.medicine.prescription.MedicinePrescriptionRepository;
import com.pashe.app.medicine.prescription.MedicinePrescriptionRepository.Image;
import com.pashe.app.medicine.tracking.MedicineTrackingDtos.AddStock;
import com.pashe.app.medicine.tracking.MedicineTrackingService;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

import static com.pashe.app.medicine.pharmacy.UrgentMedicineDtos.*;

@Service
class UrgentMedicineService {
    private static final int ROUND_LIMIT = 15;
    private static final int REQUESTS_PER_HOUR = 5;
    private final UrgentMedicineRepository requests;
    private final PharmacyOperationsRepository pharmacies;
    private final PharmacyApplicationRepository applications;
    private final MedicineCatalogRepository catalog;
    private final MedicinePrescriptionRepository prescriptions;
    private final UserMedicineRepository medicines;
    private final MedicineTrackingService inventory;
    private final Clock clock;
    private final boolean demo;

    UrgentMedicineService(UrgentMedicineRepository requests, PharmacyOperationsRepository pharmacies,
                          PharmacyApplicationRepository applications, MedicineCatalogRepository catalog,
                          MedicinePrescriptionRepository prescriptions, UserMedicineRepository medicines,
                          MedicineTrackingService inventory, Clock clock, Environment environment) {
        this.requests = requests;
        this.pharmacies = pharmacies;
        this.applications = applications;
        this.catalog = catalog;
        this.prescriptions = prescriptions;
        this.medicines = medicines;
        this.inventory = inventory;
        this.clock = clock;
        this.demo = environment.acceptsProfiles(Profiles.of("dev"));
    }

    @Transactional
    public PatientView create(UUID patient, Create input) {
        applications.lockOwner(patient);
        var previous = requests.find(input.eventId(), false);
        if (previous.isPresent()) {
            return read(patient, input.eventId());
        }
        var now = now();
        if (requests.recentRequests(patient, now.minusHours(1)) >= REQUESTS_PER_HOUR
                || !requests.patientCanRequest(patient, now.minusDays(1))) {
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "Urgent request limit reached");
        }
        if (input.prescriptionId() != null && !prescriptions.exists(patient, input.prescriptionId())) {
            throw notFound();
        }
        Map<UUID, MedicineCatalogItem> active = activeCatalog();
        Set<UUID> seen = new HashSet<>();
        for (var item : input.items()) {
            var product = requireProduct(active, item.medicineId());
            if (!seen.add(item.medicineId())) {
                throw badRequest("List each medicine once");
            }
            if (product.prescriptionOnly() && input.prescriptionId() == null) {
                throw badRequest("A prescription is required for this request");
            }
            if (item.userMedicineId() != null) {
                var refill = medicines.findById(patient, item.userMedicineId()).orElseThrow(this::notFound);
                if (!item.medicineId().equals(refill.medicineId()) || !"ACTIVE".equals(refill.status())) {
                    throw badRequest("Refill must refer to an active record for the requested medicine");
                }
            }
        }

        requests.create(patient, input, now);
        for (var item : input.items()) {
            var product = active.get(item.medicineId());
            requests.line(input.eventId(), patient, item.medicineId(), item.quantity(),
                item.allowAlternative() && !product.doNotSubstitute(), item.userMedicineId());
        }
        var row = requests.find(input.eventId(), false).orElseThrow();
        dispatch(row, 2, now);
        return patientView(row, now);
    }

    public List<PatientView> list(UUID patient) {
        var now = now();
        return requests.owned(patient).stream().map(row -> patientView(row, now)).toList();
    }

    public PatientView read(UUID patient, UUID id) {
        return patientView(patientRequest(patient, id, false), now());
    }

    @Transactional
    public PatientView widen(UUID patient, UUID id) {
        var row = patientRequest(patient, id, true);
        var now = now();
        requireOpen(row, now);
        if (row.radius() < 20) {
            if (requests.positiveReply(id, demo) || (row.radius() < 10 && !requests.invites(id).isEmpty())) {
                throw conflict("The request is still receiving nearby replies");
            }
            dispatch(row, 20, now);
            requests.round(id, 20, null);
        }
        return read(patient, id);
    }

    @Transactional
    public PatientView allowAlternatives(UUID patient, UUID id) {
        var row = patientRequest(patient, id, true);
        var now = now();
        requireOpen(row, now);
        if (requests.positiveReply(id, demo)) {
            throw conflict("Review the available replies before changing the request");
        }
        var active = activeCatalog();
        boolean changed = false;
        for (var line : requests.lines(id)) {
            var product = active.get(line.medicineId());
            if (product != null && !product.controlledMedicine() && !product.doNotSubstitute()) {
                changed |= requests.allowAlternative(id, line.medicineId());
            }
        }
        if (changed && row.radius() < 20) {
            requests.round(id, row.radius(), row.radius() < 10 ? now : null);
        }
        return read(patient, id);
    }

    public List<InboxView> inbox(UUID owner) {
        var shop = shopForOwner(owner, false);
        var now = now();
        return requests.inbox(shop.id(), now).stream().map(row -> inboxView(row, shop.id())).toList();
    }

    public List<Alternative> alternatives(UUID owner, UUID request, UUID requestedId) {
        var shop = shopForOwner(owner, false);
        var row = requests.find(request, false).orElseThrow(this::notFound);
        requests.invite(request, shop.id()).orElseThrow(this::notFound);
        requireOpen(row, now());
        var line = requests.lines(request).stream().filter(item -> item.medicineId().equals(requestedId))
            .findFirst().orElseThrow(this::notFound);
        if (!line.allowAlternative()) return List.of();
        var active = activeCatalog();
        var original = requireProduct(active, requestedId);
        return active.values().stream()
            .filter(item -> !item.id().equals(requestedId) && interchangeable(original, item, row.prescription()))
            .sorted(Comparator.comparing(MedicineCatalogItem::brandName))
            .map(item -> new Alternative(item.id(), item.brandName(), item.form())).toList();
    }

    @Transactional(readOnly = true)
    public Image prescription(UUID owner, UUID id) {
        var shop = shopForOwner(owner, false);
        var row = requests.find(id, false).orElseThrow(this::notFound);
        requests.invite(id, shop.id()).orElseThrow(this::notFound);
        var effective = effectiveStatus(row, now());
        boolean canView = effective == Status.OPEN
            || (effective == Status.RESERVED && shop.id().equals(row.pharmacy()));
        if (!canView || row.prescription() == null) {
            throw notFound();
        }
        return prescriptions.findImage(row.patient(), row.prescription()).orElseThrow(this::notFound);
    }

    @Transactional
    public InboxView reply(UUID owner, UUID id, Reply input) {
        var row = requests.find(id, true).orElseThrow(this::notFound);
        var shop = shopForOwner(owner, true);
        requests.invite(id, shop.id()).orElseThrow(this::notFound);
        var now = now();
        requireOpen(row, now);
        var lines = byId(requests.lines(id), Line::medicineId);
        var entries = byId(input.items(), ReplyInput::requestedId);
        if (!lines.keySet().equals(entries.keySet())) {
            throw badRequest("Reply to each requested medicine once");
        }

        var active = activeCatalog();
        var offers = new ArrayList<Offer>();
        var availableProducts = new HashSet<UUID>();
        for (var line : lines.values()) {
            var entry = entries.get(line.medicineId());
            if (entry.quantity() > line.quantity() || (entry.offeredId() == null) != (entry.quantity() == 0)) {
                throw badRequest("Use zero for unavailable medicines and keep offered quantities within the request");
            }
            if (entry.quantity() == 0) {
                offers.add(new Offer(line.medicineId(), null, null, 0, null));
                continue;
            }
            var offered = requireProduct(active, entry.offeredId());
            var requested = requireProduct(active, line.medicineId());
            if (!offered.id().equals(requested.id()) && (!line.allowAlternative()
                    || !interchangeable(requested, offered, row.prescription()))) {
                throw badRequest("The offered brand is not an eligible alternative");
            }
            availableProducts.add(offered.id());
            offers.add(new Offer(line.medicineId(), offered.id(), offered.brandName(), entry.quantity(), price(shop, offered)));
        }
        for (var offer : offers) {
            if (offer.quantity() > 0) {
                var state = offer.quantity() < lines.get(offer.requestedId()).quantity() ? "LOW" : "IN_STOCK";
                requests.reportedStock(shop.id(), offer.offeredId(), state, now);
            }
            if (!availableProducts.contains(offer.requestedId())) {
                requests.reportedStock(shop.id(), offer.requestedId(), "OUT", now);
            }
        }

        requests.reply(id, shop.id(), offers, now);
        return inboxView(row, shop.id());
    }

    @Transactional
    public PatientView reserve(UUID patient, UUID id, UUID shopId) {
        var row = patientRequest(patient, id, true);
        var now = now();
        if (effectiveStatus(row, now) == Status.RESERVED && shopId.equals(row.pharmacy())) {
            return read(patient, id);
        }
        requireOpen(row, now);
        var shop = pharmacies.lockPublished(shopId, demo).orElseThrow(this::notFound);
        if (!opening(shop, now).open()) {
            throw conflict("This pharmacy is closed");
        }
        var invite = requests.invite(id, shopId).orElseThrow(this::notFound);
        var positive = requests.offers(id, shopId).stream().filter(offer -> offer.quantity() > 0).toList();
        if (positive.isEmpty() || invite.repliedAt() == null) {
            throw conflict("There are no available medicines in this reply");
        }
        var active = activeCatalog();
        var offeredIds = positive.stream().map(Offer::offeredId).distinct().toList();
        for (var sku : offeredIds) {
            requireProduct(active, sku);
            var current = requests.availability(shopId, sku).orElse(null);
            boolean laterOut = current != null && current.state().equals("OUT") && !current.updatedAt().isBefore(invite.repliedAt());
            if (laterOut || requests.unavailableForHold(shopId, sku, invite.repliedAt(), now)) {
                throw conflict("A medicine in this reply is already held or no longer available");
            }
        }
        requests.reserve(id, shopId, offeredIds, now.plusHours(1));
        return read(patient, id);
    }

    @Transactional
    public InboxView collect(UUID owner, UUID id) {
        var row = requests.find(id, true).orElseThrow(this::notFound);
        var shop = shopForOwner(owner, true);
        if (!shop.id().equals(row.pharmacy())) {
            throw notFound();
        }
        var now = now();
        var status = effectiveStatus(row, now);
        if (status == Status.RESERVED) {
            requests.finishHold(id, now, true);
            requests.state(id, Status.COLLECTED, now);
        } else if (status != Status.COLLECTED && status != Status.COMPLETED) {
            throw conflict("This pickup hold is no longer active");
        }
        return inboxView(requests.find(id, false).orElseThrow(), shop.id());
    }

    @Transactional
    public PatientView complete(UUID patient, UUID id, Purchase confirmed) {
        var row = patientRequest(patient, id, true);
        if (row.status() == Status.COMPLETED) {
            return read(patient, id);
        }
        if (row.status() != Status.COLLECTED) {
            throw conflict("The pharmacy must mark the order picked up first");
        }
        var offers = byId(requests.offers(id, row.pharmacy()).stream().filter(item -> item.quantity() > 0).toList(),
            Offer::requestedId);
        var quantities = byId(confirmed.items(), PurchaseInput::requestedId);
        if (!offers.keySet().equals(quantities.keySet())) {
            throw badRequest("Confirm the quantity collected for every offered medicine");
        }
        for (var item : quantities.values()) {
            if (item.quantity() > offers.get(item.requestedId()).quantity()) {
                throw badRequest("Collected quantities cannot exceed the held quantities");
            }
        }

        for (var line : requests.lines(id)) {
            var item = quantities.get(line.medicineId());
            if (item == null) continue;

            boolean restocked = false;
            if (item.quantity() > 0 && line.userMedicineId() != null) {
                var medicine = medicines.lockById(patient, line.userMedicineId()).orElse(null);
                if (medicine != null && "ACTIVE".equals(medicine.status())) {
                    UUID event = UUID.nameUUIDFromBytes(("urgent-medicine:" + id + ":" + line.medicineId())
                        .getBytes(StandardCharsets.UTF_8));
                    inventory.addStock(patient, line.userMedicineId(), new AddStock(event, BigDecimal.valueOf(item.quantity())));
                    restocked = true;
                }
            }
            requests.purchase(id, line.medicineId(), item.quantity(), restocked);
        }
        requests.state(id, Status.COMPLETED, null);
        return read(patient, id);
    }

    @Transactional
    public PatientView cancel(UUID patient, UUID id) {
        var row = patientRequest(patient, id, true);
        var now = now();
        var status = effectiveStatus(row, now);
        if (status == Status.OPEN || status == Status.RESERVED) {
            requests.finishHold(id, now, false);
            requests.state(id, Status.CANCELLED, null);
        } else if (status != Status.CANCELLED) {
            throw conflict("This request can no longer be cancelled");
        }
        return read(patient, id);
    }

    @Transactional
    public void tick(UUID id) {
        var row = requests.find(id, true).orElse(null);
        if (row == null) return;
        var now = now();
        var status = effectiveStatus(row, now);
        if (status == Status.EXPIRED && row.status() != Status.EXPIRED) {
            requests.finishHold(id, now, false);
            requests.state(id, Status.EXPIRED, null);
        } else if (status == Status.OPEN && row.nextRound() != null && !row.nextRound().isAfter(now)) {
            if (requests.positiveReply(id, demo)) {
                // If the offers are withdrawn, the next scan can still widen the request.
                requests.round(id, row.radius(), now.plusMinutes(1));
                return;
            }
            int radius = row.radius() == 2 ? 5 : 10;
            dispatch(row, radius, now);
            requests.round(id, radius, radius < 10 ? now.plusMinutes(3) : null);
        }
    }

    private void dispatch(RequestRow row, int radius, OffsetDateTime now) {
        Set<UUID> invited = requests.invites(row.id()).stream().map(UrgentMedicineRepository.Invite::pharmacy)
            .collect(Collectors.toSet());
        var lines = requests.lines(row.id());
        var requesterShop = pharmacies.own(row.patient(), false).map(ShopRow::id).orElse(null);
        record Candidate(UUID shop, BigDecimal distance, int stockSignal) {}
        var candidates = new ArrayList<Candidate>();
        BigDecimal range = BigDecimal.valueOf(radius);
        for (var shop : pharmacies.nearLatitude(row.latitude(), range.divide(BigDecimal.valueOf(110), 6, RoundingMode.UP), demo)) {
            if (invited.contains(shop.id()) || shop.id().equals(requesterShop)) continue;
            var distance = BookingDistanceCalculator.distanceKm(row.latitude(), row.longitude(), shop.latitude(), shop.longitude());
            if (distance.compareTo(range) > 0 || !opening(shop, now).open()) continue;

            int signal = 0;
            int unavailable = 0;
            for (var line : lines) {
                var stock = requests.availability(shop.id(), line.medicineId()).orElse(null);
                if (stock == null || stock.updatedAt().isBefore(now.minusDays(7))) continue;
                if (stock.state().equals("OUT")) {
                    if (!line.allowAlternative()) unavailable++;
                } else signal++;
            }
            if (unavailable < lines.size()) candidates.add(new Candidate(shop.id(), distance, signal));
        }
        candidates.stream().sorted(Comparator.comparingInt(Candidate::stockSignal).reversed()
                .thenComparing(Candidate::distance).thenComparing(Candidate::shop))
            .limit(ROUND_LIMIT).forEach(item -> requests.invite(row.id(), item.shop(), item.distance(), now));
    }

    private PatientView patientView(RequestRow row, OffsetDateTime now) {
        var lines = requests.lines(row.id());
        Map<UUID, Line> byMedicine = byId(lines, Line::medicineId);
        var state = effectiveStatus(row, now);
        var invites = requests.invites(row.id());
        var replies = new ArrayList<PharmacyReply>();
        for (var invite : invites) {
            if (invite.repliedAt() == null) continue;
            var shop = pharmacies.published(invite.pharmacy(), demo).orElse(null);
            if (shop == null && invite.pharmacy().equals(row.pharmacy())) {
                shop = pharmacies.previousReservationShop(invite.pharmacy()).orElse(null);
            }
            if (shop == null) continue;
            var items = requests.offers(row.id(), shop.id());
            boolean all = !items.isEmpty() && items.size() == lines.size()
                && items.stream().allMatch(item -> item.quantity() == byMedicine.get(item.requestedId()).quantity());
            var opening = opening(shop, now);
            BigDecimal rate = requests.replyPercentage(shop.id(), now.minusDays(30));
            replies.add(new PharmacyReply(shop.id(), shop.name(), shop.address(), shop.phone(), invite.distance(),
                opening.open(), opening.openUntil(), all, rate, items));
        }
        replies.sort(Comparator.comparing((PharmacyReply reply) -> !reply.allAvailable())
            .thenComparing(reply -> reply.items().stream().noneMatch(item -> item.quantity() > 0))
            .thenComparing(PharmacyReply::distanceKm));
        return new PatientView(row.id(), state, row.expires(), row.radius(), invites.size(),
            row.pharmacy(), row.holdUntil(), lines, replies, requests.purchases(row.id()));
    }

    private InboxView inboxView(RequestRow row, UUID shop) {
        var invite = requests.invite(row.id(), shop).orElseThrow(this::notFound);
        var state = effectiveStatus(row, now());
        boolean selected = shop.equals(row.pharmacy());
        boolean contactAllowed = selected && (state == Status.RESERVED || state == Status.COLLECTED);
        var contact = contactAllowed ? requests.contact(row.patient()) : null;
        boolean photo = row.prescription() != null
            && (state == Status.OPEN || (selected && state == Status.RESERVED))
            && prescriptions.hasImage(row.patient(), row.prescription());
        var lines = requests.lines(row.id()).stream().map(item -> new Line(item.medicineId(),
            item.medicineName(), item.quantity(), item.allowAlternative(), item.alternativeEligible(), null)).toList();
        // Pharmacy DTOs omit exact patient coordinates and the patient's medication record IDs.
        return new InboxView(row.id(), state, row.expires(), row.holdUntil(), photo, invite.distance(),
            contact == null ? null : contact.name(), contact == null ? null : contact.phone(),
            lines, requests.offers(row.id(), shop));
    }

    private RequestRow patientRequest(UUID patient, UUID id, boolean lock) {
        return requests.find(id, lock).filter(row -> row.patient().equals(patient)).orElseThrow(this::notFound);
    }

    private ShopRow shopForOwner(UUID owner, boolean lock) {
        var own = pharmacies.own(owner, lock).orElseThrow(this::notFound);
        return pharmacies.published(own.id(), demo).orElseThrow(this::notFound);
    }

    private PharmacyOperationsDtos.Opening opening(ShopRow shop, OffsetDateTime now) {
        return PharmacyHours.at(pharmacies.hours(shop.id()), shop.mode(), shop.until(), now.toInstant());
    }

    private BigDecimal price(ShopRow shop, MedicineCatalogItem product) {
        var override = requests.availability(shop.id(), product.id()).map(UrgentMedicineRepository.Availability::priceOverride);
        return override.orElseGet(() -> product.mrp().multiply(BigDecimal.ONE.subtract(shop.discountPercent().movePointLeft(2)))
            .setScale(2, RoundingMode.HALF_UP));
    }

    private Map<UUID, MedicineCatalogItem> activeCatalog() {
        return byId(catalog.findAllActive(), MedicineCatalogItem::id);
    }

    private MedicineCatalogItem requireProduct(Map<UUID, MedicineCatalogItem> active, UUID id) {
        var product = active.get(id);
        if (product == null || product.controlledMedicine()) {
            throw badRequest("Choose an eligible catalog medicine");
        }
        return product;
    }

    private boolean interchangeable(MedicineCatalogItem original, MedicineCatalogItem other, UUID prescriptionId) {
        if (other.controlledMedicine() || original.doNotSubstitute() || other.doNotSubstitute()
                || (other.prescriptionOnly() && prescriptionId == null)
                || !original.form().equalsIgnoreCase(other.form()) || original.ingredients().isEmpty()
                || original.ingredients().size() != other.ingredients().size()) {
            return false;
        }
        var alternative = byId(other.ingredients(), MedicineCatalogItem.Ingredient::id);
        return original.ingredients().stream().allMatch(ingredient -> {
            var match = alternative.get(ingredient.id());
            return match != null && ingredient.strength().compareTo(match.strength()) == 0
                && ingredient.strengthUnit().equalsIgnoreCase(match.strengthUnit());
        });
    }

    private <T> Map<UUID, T> byId(List<T> list, Function<T, UUID> key) {
        var result = new LinkedHashMap<UUID, T>();
        for (var item : list) {
            if (result.putIfAbsent(key.apply(item), item) != null) {
                throw badRequest("Each medicine can appear only once");
            }
        }
        return result;
    }

    private void requireOpen(RequestRow row, OffsetDateTime now) {
        if (effectiveStatus(row, now) != Status.OPEN) throw conflict("This request is no longer open");
    }

    private Status effectiveStatus(RequestRow row, OffsetDateTime now) {
        return (row.status() == Status.OPEN && !row.expires().isAfter(now))
            || (row.status() == Status.RESERVED && !row.holdUntil().isAfter(now)) ? Status.EXPIRED : row.status();
    }

    private OffsetDateTime now() { return clock.instant().atOffset(ZoneOffset.UTC); }
    private ResponseStatusException notFound() { return new ResponseStatusException(HttpStatus.NOT_FOUND); }
    private ResponseStatusException badRequest(String reason) { return new ResponseStatusException(HttpStatus.BAD_REQUEST, reason); }
    private ResponseStatusException conflict(String reason) { return new ResponseStatusException(HttpStatus.CONFLICT, reason); }
}
