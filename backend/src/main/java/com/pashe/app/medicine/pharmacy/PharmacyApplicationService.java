
package com.pashe.app.medicine.pharmacy;

import com.pashe.app.medicine.shared.MedicineImageUpload;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.util.List;
import java.util.UUID;

import static com.pashe.app.medicine.pharmacy.PharmacyApplicationDtos.*;

@Service
class PharmacyApplicationService {
    private final PharmacyApplicationRepository repository;

    PharmacyApplicationService(PharmacyApplicationRepository repository) {
        this.repository = repository;
    }

    View mine(UUID owner) {
        return repository.findMine(owner).orElseThrow(this::notFound);
    }

    @Transactional(rollbackFor = IOException.class)
    public View save(UUID owner, Application data, MultipartFile file) throws IOException {
        var image = file == null ? null : MedicineImageUpload.read(file);
        repository.lockOwner(owner);
        var existing = repository.findMine(owner);
        if (existing.isEmpty()) {
            if (image == null) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Attach a licence photo");
            }
            repository.insert(owner, data, image);
        } else {
            var shop = repository.findLocked(existing.get().id()).orElseThrow(this::notFound);
            if (shop.status() == Status.SUSPENDED) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "This pharmacy is suspended");
            }
            boolean phoneChanged = !shop.phone().equals(PharmacyApplicationRepository.phone(data.phone()));
            boolean numberChanged = !shop.licenceNumber().equals(data.licenceNumber().strip());
            if (numberChanged && image == null) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Attach a photo matching the new licence number");
            }
            repository.update(shop.id(), data, image,
                numberChanged || image != null || phoneChanged || shop.status() == Status.REJECTED, phoneChanged);
        }
        return mine(owner);
    }

    List<View> queue(Status status) {
        return repository.reviewQueue(status);
    }

    @Transactional
    public void review(UUID admin, UUID id, Review review) {
        var shop = repository.findLocked(id).orElseThrow(this::notFound);
        var decision = review.status();
        String reason = review.reason() == null ? "" : review.reason().strip();
        if (decision == Status.PENDING || ((decision == Status.REJECTED || decision == Status.SUSPENDED) && reason.isEmpty())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A reason is required for rejection or suspension");
        }
        boolean pendingDecision = shop.status() == Status.PENDING
            && (decision == Status.APPROVED || decision == Status.REJECTED);
        boolean suspend = shop.status() == Status.APPROVED && decision == Status.SUSPENDED;
        if (!pendingDecision && !suspend) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Invalid pharmacy review transition");
        }
        repository.review(id, decision, admin, reason.isEmpty() ? null : reason);
    }

    MedicineImageUpload.Image ownerLicence(UUID user) {
        return adminLicence(mine(user).id());
    }

    MedicineImageUpload.Image adminLicence(UUID id) {
        return repository.licence(id).orElseThrow(this::notFound);
    }

    private ResponseStatusException notFound() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND);
    }
}
