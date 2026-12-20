package dev.rdac.iso8583.api;

import dev.rdac.iso8583.ingest.AuthMessageReceived;
import dev.rdac.iso8583.ingest.MessageIngestService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.SortedMap;

@RestController
class MessageController {

    record ParseRequest(@NotBlank String message) { }

    /**
     * What POST /messages returns: the stored message, with the PAN masked.
     *
     * <p>Its own record rather than the Kafka event: the HTTP API and the event contract are
     * separate contracts and can change independently.
     */
    record IngestResponse(long id, String mti, Instant receivedAt, SortedMap<Integer, String> fields) {

        static IngestResponse from(AuthMessageReceived stored) {
            return new IngestResponse(stored.messageId(), stored.mti(), stored.receivedAt(), stored.fields());
        }
    }

    private final MessageIngestService ingestService;

    // Spring injects the transactional proxy of the service here, so calls through
    // this field run inside the service's @Transactional boundary.
    MessageController(MessageIngestService ingestService) {
        this.ingestService = ingestService;
    }

    @PostMapping("/messages")
    IngestResponse ingest(@Valid @RequestBody ParseRequest request) {
        return IngestResponse.from(ingestService.ingest(request.message()));
    }
}
