package dev.rdac.iso8583.api;

import dev.rdac.iso8583.ingest.MessageIngestService;
import dev.rdac.iso8583.parser.Iso8583Parser;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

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

    @BeforeEach
    void delegateToRealParser() {
        // The mock skips persistence but still parses, so the existing HTTP assertions
        // (fields, ordering, 400 on malformed input) keep testing real behaviour.
        when(ingestService.ingest(anyString()))
                .thenAnswer(invocation -> Iso8583Parser.parse(invocation.getArgument(0)));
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
    void parsesValidMessage() throws Exception {
     // POST the fixture as JSON → 200, body contains the parsed MTI and fields
     // {"mti":{"version":0,"messageClass":2,...},"fields":{...}}
     mockMvc.perform(post("/messages")
                     .contentType(MediaType.APPLICATION_JSON)
                     .content("""
                             {"message": "0220702000000200000016411111111111111100000000000001000000012300"}
                             """))
                     .andExpect(status().isOk()) //200
                     .andExpect(jsonPath("$.mti.version").value(0))
                     .andExpect(jsonPath("$.mti.clzz").value(2))
                     .andExpect(jsonPath("$.mti.function").value(2))
                     .andExpect(jsonPath("$.mti.originator").value(0))
                     .andExpect(jsonPath("$.fields['2']").value("4111111111111111"))
                     .andExpect(jsonPath("$.fields['39']").value("00"));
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
