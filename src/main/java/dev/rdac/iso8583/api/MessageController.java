package dev.rdac.iso8583.api;

import dev.rdac.iso8583.ingest.MessageIngestService;
import dev.rdac.iso8583.parser.Iso8583Message;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
class MessageController {

    record ParseRequest(@NotBlank String message) { }

    private final MessageIngestService ingestService;

    // Spring injects the transactional proxy of the service here, so calls through
    // this field run inside the service's @Transactional boundary.
    MessageController(MessageIngestService ingestService) {
        this.ingestService = ingestService;
    }

    @PostMapping("/messages")
    Iso8583Message parse(@Valid @RequestBody ParseRequest request) {
        return ingestService.ingest(request.message());
    }
}
