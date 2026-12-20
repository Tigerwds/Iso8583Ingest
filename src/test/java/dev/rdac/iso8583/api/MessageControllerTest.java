package dev.rdac.iso8583.api;

import dev.rdac.iso8583.ingest.AuthMessageReceived;
import dev.rdac.iso8583.ingest.MessageIngestService;
import dev.rdac.iso8583.parser.Iso8583Parser;
import dev.rdac.iso8583.persistence.AuthMessage;
import dev.rdac.iso8583.persistence.AuthMessageMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.TreeMap;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// @WebMvcTest loads only the web layer (controllers, advice, validation, JSON), not
// services, repositories or a datasource. The service is replaced with a Mockito mock.
@WebMvcTest(MessageController.class)
class MessageControllerTest {
    private static final String SAMPLE =
            "0220702000000200000016411111111111111100000000000001000000012300";

    @Autowired
    MockMvc mockMvc;

    @MockitoBean
    MessageIngestService ingestService;

    private static final Instant RECEIVED_AT = Instant.parse("2026-12-17T10:15:30.123456Z");

    @BeforeEach
    void delegateToRealParserAndMapper() {
        // The mock skips the database but still runs the real parser and mapper (including
        // PAN masking), so the HTTP assertions test real behaviour. Malformed input still
        // throws Iso8583ParseException → 400. The id is what the database would assign.
        when(ingestService.ingest(anyString())).thenAnswer(invocation -> {
            AuthMessage entity = AuthMessageMapper.toEntity(
                    Iso8583Parser.parse(invocation.getArgument(0)), RECEIVED_AT);
            return new AuthMessageReceived(42L, entity.getMti(), entity.getReceivedAt(),
                    new TreeMap<>(entity.getFields()));
        });
    }

    @Test
    void passesRawMessageToIngestService() throws Exception {
     mockMvc.perform(post("/messages")
                     .contentType(MediaType.APPLICATION_JSON)
                     .content("""
                             {"message": "%s"}
                             """.formatted(SAMPLE)))
                     .andExpect(status().isOk());

     verify(ingestService).ingest(SAMPLE);
    }

    @Test
    void returnsStoredMessage() throws Exception {
     // POST the fixture as JSON → 200, body is the stored message:
     // {"id":42,"mti":"0220","receivedAt":"...","fields":{"2":"411111******1111",...}}
     mockMvc.perform(post("/messages")
                     .contentType(MediaType.APPLICATION_JSON)
                     .content("""
                             {"message": "0220702000000200000016411111111111111100000000000001000000012300"}
                             """))
                     .andExpect(status().isOk()) //200
                     .andExpect(jsonPath("$.id").value(42))
                     .andExpect(jsonPath("$.mti").value("0220"))
                     .andExpect(jsonPath("$.receivedAt").value("2026-12-17T10:15:30.123456Z"))
                     .andExpect(jsonPath("$.fields['3']").value("000000"))
                     .andExpect(jsonPath("$.fields['39']").value("00"));
    }

    @Test
    void neverReturnsTheFullCardNumber() throws Exception {
     String body = mockMvc.perform(post("/messages")
                     .contentType(MediaType.APPLICATION_JSON)
                     .content("""
                             {"message": "%s"}
                             """.formatted(SAMPLE)))
                     .andExpect(status().isOk())
                     .andExpect(jsonPath("$.fields['2']").value("411111******1111"))
                     .andReturn().getResponse().getContentAsString();

     // Checked on the raw body too, so a full PAN anywhere in the response fails the test.
     assertThat(body).doesNotContain("4111111111111111");
    }

    @Test
    void returnsFieldsInAscendingOrderInJson() throws Exception {
     // jsonPath can't see key order, so check the raw body: keys must appear 2, 3, 4, 11, 39.
     String body = mockMvc.perform(post("/messages")
                     .contentType(MediaType.APPLICATION_JSON)
                     .content("""
                             {"message": "0220702000000200000016411111111111111100000000000001000000012300"}
                             """))
                     .andExpect(status().isOk())
                     .andReturn().getResponse().getContentAsString();

     assertThat(body).containsSubsequence("\"2\":", "\"3\":", "\"4\":", "\"11\":", "\"39\":");
    }

    @Test
    void rejectsBlankMessage() throws Exception {
     // POST {"message":""} → 400 from bean validation
     mockMvc.perform(post("/messages")
                     .contentType(MediaType.APPLICATION_JSON)
                     .content("""
                             {"message": ""}
                             """))
                     .andExpect(status().isBadRequest()); //400

     // Bean validation rejects the request before the controller method runs.
     verify(ingestService, never()).ingest(anyString());
    }

    @Test
    void rejectsMalformedMessage() throws Exception {
     // POST garbage → 400  (will FAIL until the @ControllerAdvice exists)
     mockMvc.perform(post("/messages")
                     .contentType(MediaType.APPLICATION_JSON)
                     .content("""
                             {"message": "garbage"}
                             """))
                     .andExpect(status().isBadRequest()); //400
    }
}
