package dev.rdac.iso8583.api;

import dev.rdac.iso8583.parser.Iso8583Message;
import dev.rdac.iso8583.parser.Iso8583Parser;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
class MessageController {

    record ParseRequest(@NotBlank String message) { }

    @PostMapping("/messages")
    Iso8583Message parse(@Valid @RequestBody ParseRequest request) {
        return Iso8583Parser.parse(request.message);
    }
}