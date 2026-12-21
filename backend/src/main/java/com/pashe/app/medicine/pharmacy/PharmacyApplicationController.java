
package com.pashe.app.medicine.pharmacy;

import com.pashe.app.medicine.shared.MedicineImageUpload.Image;
import jakarta.validation.Valid;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.security.Principal;
import java.util.List;
import java.util.UUID;

import static com.pashe.app.medicine.pharmacy.PharmacyApplicationDtos.*;

@RestController
@RequestMapping("/api/v1")
class PharmacyApplicationController {
    private final PharmacyApplicationService service;

    PharmacyApplicationController(PharmacyApplicationService service) {
        this.service = service;
    }

    @GetMapping("/medicine/pharmacies/application")
    View myApplication(Principal principal) {
        return service.mine(id(principal));
    }

    @PutMapping(path = "/medicine/pharmacies/application", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    View save(Principal principal, @Valid @RequestPart Application profile,
              @RequestPart(required = false) MultipartFile licence) throws IOException {
        return service.save(id(principal), profile, licence);
    }

    @GetMapping("/medicine/pharmacies/application/licence")
    ResponseEntity<byte[]> myLicence(Principal principal) {
        return image(service.ownerLicence(id(principal)));
    }

    @GetMapping("/admin/medicine-pharmacies")
    List<View> reviewQueue(@RequestParam(defaultValue = "PENDING") Status status) {
        return service.queue(status);
    }

    @GetMapping("/admin/medicine-pharmacies/{id}/licence")
    ResponseEntity<byte[]> reviewLicence(@PathVariable UUID id) {
        return image(service.adminLicence(id));
    }

    @PostMapping("/admin/medicine-pharmacies/{id}/review")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void review(Principal principal, @PathVariable UUID id, @Valid @RequestBody Review review) {
        service.review(id(principal), id, review);
    }

    private ResponseEntity<byte[]> image(Image image) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore().cachePrivate())
            .contentType(MediaType.parseMediaType(image.contentType()))
            .header("X-Content-Type-Options", "nosniff").body(image.bytes());
    }

    private UUID id(Principal principal) {
        return UUID.fromString(principal.getName());
    }
}
