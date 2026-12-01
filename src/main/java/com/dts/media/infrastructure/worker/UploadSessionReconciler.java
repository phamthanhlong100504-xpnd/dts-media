package com.dts.media.infrastructure.worker;

import com.dts.media.application.enums.MediaStatus;
import com.dts.media.application.enums.UploadSessionStatus;
import com.dts.media.application.service.UploadService;
import com.dts.media.domain.entity.UploadSession;
import com.dts.media.domain.repository.MediaRepository;
import com.dts.media.domain.repository.UploadSessionRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

/** Reconciles stale PENDING and UPLOADING sessions so broker/client failures do not leave orphaned uploads. */
@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "media.upload.reconciler.enabled", havingValue = "true", matchIfMissing = true)
public class UploadSessionReconciler {

    private final UploadSessionRepository uploadSessionRepository;
    private final MediaRepository mediaRepository;
    private final UploadService uploadService;
    private final TransactionTemplate transactionTemplate;

    @Value("${media.url.put-expiry-minutes:15}")
    private int putUrlExpiryMinutes;

    @Value("${media.upload.reconciler.uploading-stale-minutes:15}")
    private int uploadingStaleMinutes;

    @Value("${media.upload.reconciler.uploading-timeout-minutes:60}")
    private int uploadingTimeoutMinutes;

    @Scheduled(fixedDelayString = "${media.upload.reconciler.delay-ms:300000}")
    public void reconcile() {
        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
        reconcileExpiredPending(now);
        reconcileStaleUploading(now);
    }

    void reconcileExpiredPending(OffsetDateTime now) {
        OffsetDateTime pendingCutoff = now.minusMinutes(Math.max(1, putUrlExpiryMinutes) + 5L);
        List<UploadSession> expired = uploadSessionRepository
                .findTop100ByStatusAndDeletedAtIsNullAndStartedAtBeforeOrderByStartedAtAsc(
                        UploadSessionStatus.PENDING, pendingCutoff);
        for (UploadSession candidate : expired) {
            try {
                expirePendingSession(candidate.getId(), pendingCutoff, now);
            } catch (Exception e) {
                log.warn("Failed to expire stale PENDING upload session {}", candidate.getId(), e);
            }
        }
    }

    void reconcileStaleUploading(OffsetDateTime now) {
        OffsetDateTime staleCutoff = now.minusMinutes(Math.max(1, uploadingStaleMinutes));
        OffsetDateTime timeoutCutoff = now.minusMinutes(Math.max(uploadingStaleMinutes, uploadingTimeoutMinutes));
        List<UploadSession> stale = uploadSessionRepository
                .findTop100ByStatusAndDeletedAtIsNullAndStartedAtBeforeOrderByStartedAtAsc(
                        UploadSessionStatus.UPLOADING, staleCutoff);
        for (UploadSession candidate : stale) {
            try {
                if (candidate.getMediaId() != null) {
                    uploadService.verifyUpload(candidate.getId(), candidate.getMediaId());
                }
                if (candidate.getStartedAt() != null && candidate.getStartedAt().isBefore(timeoutCutoff)) {
                    failTimedOutUploadingSession(candidate.getId(), timeoutCutoff, now);
                }
            } catch (Exception e) {
                log.warn("Failed to reconcile stale UPLOADING session {}", candidate.getId(), e);
            }
        }
    }

    private void expirePendingSession(UUID sessionId, OffsetDateTime cutoff, OffsetDateTime now) {
        transactionTemplate.executeWithoutResult(status -> {
            UploadSession session = uploadSessionRepository.findByIdForUpdate(sessionId).orElse(null);
            if (session == null || session.getDeletedAt() != null
                    || session.getStatus() != UploadSessionStatus.PENDING
                    || session.getStartedAt() == null || !session.getStartedAt().isBefore(cutoff)) {
                return;
            }
            session.setStatus(UploadSessionStatus.EXPIRED);
            session.setFailureReason("Upload session expired before confirmation");
            session.setFinishedAt(now);
            session.setUpdatedAt(now);
            uploadSessionRepository.save(session);
            markMediaFailedIfUploading(session.getMediaId(), now);
            log.info("Expired stale PENDING upload session {}", sessionId);
        });
    }

    private void failTimedOutUploadingSession(UUID sessionId, OffsetDateTime timeoutCutoff, OffsetDateTime now) {
        transactionTemplate.executeWithoutResult(status -> {
            UploadSession session = uploadSessionRepository.findByIdForUpdate(sessionId).orElse(null);
            if (session == null || session.getDeletedAt() != null
                    || session.getStatus() != UploadSessionStatus.UPLOADING
                    || session.getStartedAt() == null || !session.getStartedAt().isBefore(timeoutCutoff)) {
                return;
            }
            session.setStatus(UploadSessionStatus.FAILED);
            session.setFailureReason("Upload verification timed out");
            session.setFinishedAt(now);
            session.setUpdatedAt(now);
            uploadSessionRepository.save(session);
            markMediaFailedIfUploading(session.getMediaId(), now);
            log.warn("Marked timed-out UPLOADING session {} as FAILED", sessionId);
        });
    }

    private void markMediaFailedIfUploading(UUID mediaId, OffsetDateTime now) {
        if (mediaId == null) {
            return;
        }
        mediaRepository.findById(mediaId).ifPresent(media -> {
            if (media.getDeletedAt() == null && media.getStatus() == MediaStatus.UPLOADING) {
                media.setStatus(MediaStatus.FAILED);
                media.setUpdatedAt(now);
                mediaRepository.save(media);
            }
        });
    }
}
