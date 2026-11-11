package com.halalsnap.halalsnap_backend.service;

import com.halalsnap.halalsnap_backend.exception.BadRequestException;
import com.halalsnap.halalsnap_backend.model.AppUser;
import com.halalsnap.halalsnap_backend.model.UserRole;
import com.halalsnap.halalsnap_backend.repository.AppUserRepository;
import com.halalsnap.halalsnap_backend.repository.DeviceTokenRepository;
import com.halalsnap.halalsnap_backend.repository.ManufacturerEmailRepository;
import com.halalsnap.halalsnap_backend.repository.ScanHistoryRepository;
import com.halalsnap.halalsnap_backend.repository.VerdictHistoryRepository;
import com.halalsnap.halalsnap_backend.repository.WaitlistRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class AccountService {

    private static final Logger log = LoggerFactory.getLogger(AccountService.class);

    private final AppUserRepository appUserRepository;
    private final ScanHistoryRepository scanHistoryRepository;
    private final WaitlistRepository waitlistRepository;
    private final DeviceTokenRepository deviceTokenRepository;
    private final VerdictHistoryRepository verdictHistoryRepository;
    private final ManufacturerEmailRepository manufacturerEmailRepository;
    private final SupabaseAdminService supabaseAdminService;

    public AccountService(AppUserRepository appUserRepository,
                          ScanHistoryRepository scanHistoryRepository,
                          WaitlistRepository waitlistRepository,
                          DeviceTokenRepository deviceTokenRepository,
                          VerdictHistoryRepository verdictHistoryRepository,
                          ManufacturerEmailRepository manufacturerEmailRepository,
                          SupabaseAdminService supabaseAdminService) {
        this.appUserRepository = appUserRepository;
        this.scanHistoryRepository = scanHistoryRepository;
        this.waitlistRepository = waitlistRepository;
        this.deviceTokenRepository = deviceTokenRepository;
        this.verdictHistoryRepository = verdictHistoryRepository;
        this.manufacturerEmailRepository = manufacturerEmailRepository;
        this.supabaseAdminService = supabaseAdminService;
    }

    /** A shopper deleting their own account. Admin and scholar accounts are removed by an admin instead. */
    @Transactional
    public void deleteOwnAccount(AppUser user, String supabaseId) {
        if (user.getRole() != UserRole.USER) {
            throw new BadRequestException("Admin and scholar accounts can't be deleted here. Ask an admin.");
        }
        delete(user, supabaseId);
    }

    /** An admin deleting a scholar's or shopper's account. Admins can't be deleted this way. */
    @Transactional
    public void deleteByAdmin(AppUser target, String adminEmail) {
        if (target.getEmail().equals(adminEmail)) {
            throw new BadRequestException("You can't delete your own account.");
        }
        if (target.getRole() == UserRole.ADMIN) {
            throw new BadRequestException("Admin accounts can't be deleted. Change the role first.");
        }
        if (target.getSupabaseId() == null) {
            throw new BadRequestException("This user hasn't signed in since account deletion was added. "
                    + "They need to sign in once before their account can be deleted.");
        }
        delete(target, target.getSupabaseId());
    }

    private void delete(AppUser user, String supabaseId) {
        if (!supabaseAdminService.isConfigured()) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Account deletion isn't set up yet");
        }
        // Supabase login first: if that fails, nothing is deleted and the user can try again
        try {
            supabaseAdminService.deleteUser(supabaseId);
        } catch (Exception e) {
            log.error("Supabase delete failed for {}: {}", user.getEmail(), e.getMessage());
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Couldn't delete the login. Try again.");
        }

        scanHistoryRepository.deleteAll(scanHistoryRepository.findByUser(user));
        waitlistRepository.deleteAll(waitlistRepository.findByUser(user));
        deviceTokenRepository.deleteAll(deviceTokenRepository.findByUser(user));
        // keep the verdict record (what changed and when), but drop the link to the person
        verdictHistoryRepository.findByChangedBy(user).forEach(h -> h.setChangedBy(null));
        manufacturerEmailRepository.findByReviewedBy(user.getEmail()).forEach(e -> e.setReviewedBy(null));
        appUserRepository.delete(user);
        log.info("Deleted account {}", user.getEmail());
    }
}
