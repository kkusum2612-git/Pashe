
package com.pashe.app.medicine.prescription;

import com.pashe.app.medicine.shared.MedicineImageUpload;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

@Service
public class MedicinePrescriptionService {
    private final MedicinePrescriptionRepository repository;

    public MedicinePrescriptionService(MedicinePrescriptionRepository repository) {
        this.repository = repository;
    }

    public List<MedicinePrescription> list(UUID userId) {
        return repository.findByUserId(userId);
    }

    public MedicinePrescription create(UUID userId, String doctorName, LocalDate date, MultipartFile file)
            throws IOException {
        String name = doctorName.strip();
        if (name.isEmpty() || name.length() > 150 || date == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Doctor name and prescription date are required");
        }

        var image = file == null ? null : MedicineImageUpload.read(file);
        MedicinePrescription prescription = new MedicinePrescription(UUID.randomUUID(), name, date, image != null);
        repository.insert(userId, prescription, image == null ? null :
            new MedicinePrescriptionRepository.Image(image.bytes(), image.contentType()));
        return prescription;
    }

    public void requireOwned(UUID userId, UUID id) {
        if (id != null && !repository.exists(userId, id)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Prescription not found");
        }
    }

    public MedicinePrescriptionRepository.Image getImage(UUID userId, UUID id) {
        return repository.findImage(userId, id).orElseThrow(
            () -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Prescription image not found")
        );
    }


}
