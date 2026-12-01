package com.dts.media.infrastructure.worker;

import com.dts.media.application.enums.MediaStatus;
import com.dts.media.application.enums.UploadSessionStatus;
import com.dts.media.application.service.UploadService;
import com.dts.media.domain.entity.Media;
import com.dts.media.domain.entity.UploadSession;
import com.dts.media.domain.repository.MediaRepository;
import com.dts.media.domain.repository.UploadSessionRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class UploadSessionReconcilerTest {

    @Mock
    private UploadSessionRepository uploadSessionRepository;

    @Mock
    private MediaRepository mediaRepository;

    @Mock
    private UploadService uploadService;

    @Mock
    private TransactionTemplate transactionTemplate;

    private UploadSessionReconciler reconciler;

    @BeforeEach
    void setUp() {
        reconciler = new UploadSessionReconciler(
                uploadSessionRepository, mediaRepository, uploadService, transactionTemplate);
        ReflectionTestUtils.setField(reconciler, "putUrlExpiryMinutes", 15);
        ReflectionTestUtils.setField(reconciler, "uploadingStaleMinutes", 15);
        ReflectionTestUtils.setField(reconciler, "uploadingTimeoutMinutes", 60);
    }

    private void runTransactionInline() {
        doAnswer(invocation -> {
            @SuppressWarnings("unchecked")
            Consumer<TransactionStatus> action = invocation.getArgument(0);
            action.accept(null);
            return null;
        }).when(transactionTemplate).executeWithoutResult(any());
    }

    @Test
    void expiresStalePendingSessionAndMarksMediaFailed() {
        runTransactionInline();
        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
        UUID sessionId = UUID.randomUUID();
        UUID mediaId = UUID.randomUUID();

        UploadSession session = UploadSession.builder()
                .id(sessionId)
                .mediaId(mediaId)
                .status(UploadSessionStatus.PENDING)
                .startedAt(now.minusMinutes(30))
                .build();
        Media media = Media.builder()
                .id(mediaId)
                .status(MediaStatus.UPLOADING)
                .build();

        when(uploadSessionRepository.findTop100ByStatusAndDeletedAtIsNullAndStartedAtBeforeOrderByStartedAtAsc(
                eq(UploadSessionStatus.PENDING), any()))
                .thenReturn(List.of(session));
        when(uploadSessionRepository.findByIdForUpdate(sessionId)).thenReturn(Optional.of(session));
        when(mediaRepository.findById(mediaId)).thenReturn(Optional.of(media));

        reconciler.reconcileExpiredPending(now);

        assertEquals(UploadSessionStatus.EXPIRED, session.getStatus());
        assertNotNull(session.getFinishedAt());
        assertEquals(MediaStatus.FAILED, media.getStatus());
        verify(uploadSessionRepository).save(session);
        verify(mediaRepository).save(media);
    }

    @Test
    void retriesStaleUploadingWithoutFailingBeforeHardTimeout() {
        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
        UUID sessionId = UUID.randomUUID();
        UUID mediaId = UUID.randomUUID();

        UploadSession session = UploadSession.builder()
                .id(sessionId)
                .mediaId(mediaId)
                .status(UploadSessionStatus.UPLOADING)
                .startedAt(now.minusMinutes(20))
                .build();

        when(uploadSessionRepository.findTop100ByStatusAndDeletedAtIsNullAndStartedAtBeforeOrderByStartedAtAsc(
                eq(UploadSessionStatus.UPLOADING), any()))
                .thenReturn(List.of(session));

        reconciler.reconcileStaleUploading(now);

        verify(uploadService).verifyUpload(sessionId, mediaId);
        verify(uploadSessionRepository, never()).findByIdForUpdate(any());
    }

    @Test
    void failsTimedOutUploadingSessionAfterRetry() {
        runTransactionInline();
        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
        UUID sessionId = UUID.randomUUID();
        UUID mediaId = UUID.randomUUID();

        UploadSession session = UploadSession.builder()
                .id(sessionId)
                .mediaId(mediaId)
                .status(UploadSessionStatus.UPLOADING)
                .startedAt(now.minusMinutes(90))
                .build();
        Media media = Media.builder()
                .id(mediaId)
                .status(MediaStatus.UPLOADING)
                .build();

        when(uploadSessionRepository.findTop100ByStatusAndDeletedAtIsNullAndStartedAtBeforeOrderByStartedAtAsc(
                eq(UploadSessionStatus.UPLOADING), any()))
                .thenReturn(List.of(session));
        when(uploadSessionRepository.findByIdForUpdate(sessionId)).thenReturn(Optional.of(session));
        when(mediaRepository.findById(mediaId)).thenReturn(Optional.of(media));

        reconciler.reconcileStaleUploading(now);

        verify(uploadService).verifyUpload(sessionId, mediaId);
        assertEquals(UploadSessionStatus.FAILED, session.getStatus());
        assertEquals(MediaStatus.FAILED, media.getStatus());
        verify(uploadSessionRepository).save(session);
        verify(mediaRepository).save(media);
    }
}
