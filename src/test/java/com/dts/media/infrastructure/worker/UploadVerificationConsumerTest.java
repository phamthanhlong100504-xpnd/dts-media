package com.dts.media.infrastructure.worker;

import com.dts.media.application.dto.UploadVerificationMessage;
import com.dts.media.application.service.UploadService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

@ExtendWith(MockitoExtension.class)
class UploadVerificationConsumerTest {

    @Mock
    private UploadService uploadService;

    @InjectMocks
    private UploadVerificationConsumer consumer;

    @Test
    void validMessageDelegatesToVerifyUpload() {
        UUID sessionId = UUID.randomUUID();
        UUID mediaId = UUID.randomUUID();

        consumer.consume(new UploadVerificationMessage(sessionId, mediaId));

        verify(uploadService).verifyUpload(sessionId, mediaId);
    }

    @Test
    void transientFailureIsRethrownForKafkaRetryAndDlt() {
        UUID sessionId = UUID.randomUUID();
        UUID mediaId = UUID.randomUUID();
        doThrow(new RuntimeException("Transient DB error"))
                .when(uploadService).verifyUpload(sessionId, mediaId);

        assertThrows(RuntimeException.class,
                () -> consumer.consume(new UploadVerificationMessage(sessionId, mediaId)));
    }

    @Test
    void invalidPayloadThrowsNonRetryableIllegalArgument() {
        assertThrows(IllegalArgumentException.class, () -> consumer.consume(null));
        assertThrows(IllegalArgumentException.class,
                () -> consumer.consume(new UploadVerificationMessage(UUID.randomUUID(), null)));
        verifyNoInteractions(uploadService);
    }
}
