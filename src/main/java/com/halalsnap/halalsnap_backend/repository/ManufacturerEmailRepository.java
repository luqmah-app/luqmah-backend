package com.halalsnap.halalsnap_backend.repository;

import com.halalsnap.halalsnap_backend.model.EmailType;
import com.halalsnap.halalsnap_backend.model.ManufacturerEmail;
import com.halalsnap.halalsnap_backend.model.Product;
import com.halalsnap.halalsnap_backend.model.ReviewStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

public interface ManufacturerEmailRepository extends JpaRepository<ManufacturerEmail, Long> {
    boolean existsByProductAndEmailType(Product product, EmailType emailType);

    // a reply already saved from this Resend email (webhook retries)
    boolean existsByResendEmailId(String resendEmailId);

    // a reply received after a given time, so an old reply doesn't count for a newer email
    boolean existsByProductAndEmailTypeAndReceivedAtAfter(Product product, EmailType emailType, LocalDateTime after);

    // outgoing emails sent before a cutoff, for the no-reply alert
    List<ManufacturerEmail> findByEmailTypeAndSentAtBefore(EmailType emailType, LocalDateTime cutoff);

    // all emails of one type, oldest first, for the admin no-reply list
    List<ManufacturerEmail> findByEmailTypeOrderBySentAtAsc(EmailType emailType);

    // one product's emails of one type, for resends
    List<ManufacturerEmail> findByProductAndEmailType(Product product, EmailType emailType);

    // moves sentAt forward only if it still has the value we read, so two scans can't both re-ask;
    // returns 1 for the scan that wins, 0 for the rest
    @Modifying
    @Transactional
    @Query("update ManufacturerEmail e set e.sentAt = :newSentAt where e.id = :id and e.sentAt = :expectedSentAt")
    int claimSend(@Param("id") Long id,
                  @Param("expectedSentAt") LocalDateTime expectedSentAt,
                  @Param("newSentAt") LocalDateTime newSentAt);

    // marks a reply reviewed only if it is still PENDING, so two reviewers (or two clicks) can't both
    // decide it; returns 1 for the one that wins, 0 if it was already reviewed
    @Modifying
    @Transactional
    @Query("update ManufacturerEmail e set e.reviewStatus = :decision, e.reviewedBy = :reviewer, e.reviewedAt = :at "
            + "where e.id = :id and e.reviewStatus = :pending")
    int claimReview(@Param("id") Long id,
                    @Param("decision") ReviewStatus decision,
                    @Param("reviewer") String reviewer,
                    @Param("at") LocalDateTime at,
                    @Param("pending") ReviewStatus pending);
    // replies a given person reviewed, to unlink them when their account is deleted
    List<ManufacturerEmail> findByReviewedBy(String reviewedBy);
    // replies waiting for human review, oldest first
    List<ManufacturerEmail> findByEmailTypeAndReviewStatusOrderByReceivedAtAsc(EmailType emailType, ReviewStatus reviewStatus);
}