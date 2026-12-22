package com.example.reliefops.requests;

import com.example.reliefops.common.ApiExceptionHandler;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(ReliefRequestController.class)
@Import(ApiExceptionHandler.class)
class ReliefRequestControllerTest {
    @Autowired
    MockMvc mvc;

    @MockitoBean
    ReliefRequestService service;

    @Test
    void createsResourceWithLocationHeader() throws Exception {
        UUID id = UUID.randomUUID();
        given(service.create(any())).willReturn(new ReliefRequestResponse(id, "Water", "Hatay",
                Urgency.HIGH, RequestStatus.OPEN, Instant.now(), Instant.now(), null));

        mvc.perform(post("/api/requests").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"description":"Water","location":"Hatay","urgency":"HIGH"}
                                """))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", "http://localhost/api/requests/" + id))
                .andExpect(jsonPath("$.id").value(id.toString()))
                .andExpect(jsonPath("$.status").value("OPEN"));
    }

    @Test
    void invalidInputReturnsFieldErrorsWithoutCallingService() throws Exception {
        mvc.perform(post("/api/requests").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"description":"  ","location":"","urgency":null}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.errors.description").exists())
                .andExpect(jsonPath("$.errors.location").exists())
                .andExpect(jsonPath("$.errors.urgency").exists());
        verifyNoInteractions(service);
    }

    @Test
    void rejectsOversizedDescription() throws Exception {
        mvc.perform(post("/api/requests").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"description\":\"" + "x".repeat(2001)
                                + "\",\"location\":\"Hatay\",\"urgency\":\"HIGH\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.description").exists());
        verifyNoInteractions(service);
    }

    @ParameterizedTest
    @ValueSource(strings = {"{", "{\"description\":\"Water\",\"location\":\"Hatay\",\"urgency\":\"URGENT\"}"})
    void rejectsMalformedJsonAndUnknownEnumValues(String body) throws Exception {
        mvc.perform(post("/api/requests").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));
        verifyNoInteractions(service);
    }

    @ParameterizedTest
    @ValueSource(strings = {"page=-1", "size=0", "size=101", "page=abc", "status=UNKNOWN", "incidentId=not-a-uuid", "urgency=URGENT"})
    void rejectsInvalidPaginationAndFilters(String query) throws Exception {
        mvc.perform(get("/api/requests?" + query))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));
        verifyNoInteractions(service);
    }

    @Test
    void unknownRequestReturnsNotFound() throws Exception {
        UUID id = UUID.randomUUID();
        given(service.get(id)).willThrow(new ReliefRequestNotFoundException(id));

        mvc.perform(get("/api/requests/{id}", id))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.detail").value("Relief request " + id + " was not found."));
    }

    @Test
    void invalidIdReturnsBadRequest() throws Exception {
        mvc.perform(get("/api/requests/not-a-uuid"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(service);
    }

    @Test
    void missingStatusReturnsFieldError() throws Exception {
        mvc.perform(patch("/api/requests/{id}/status", UUID.randomUUID())
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.status").exists());
        verifyNoInteractions(service);
    }

    @Test
    void invalidTransitionReturnsConflict() throws Exception {
        given(service.updateStatus(any(), any())).willThrow(
                new InvalidStatusTransitionException(RequestStatus.OPEN, RequestStatus.FULFILLED));

        mvc.perform(patch("/api/requests/{id}/status", UUID.randomUUID())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"FULFILLED\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409));
    }

    @Test
    void concurrentUpdateReturnsConflict() throws Exception {
        given(service.updateStatus(any(), any())).willThrow(new OptimisticLockingFailureException("conflict"));

        mvc.perform(patch("/api/requests/{id}/status", UUID.randomUUID())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"IN_PROGRESS\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value(
                        "This request was changed concurrently. Retrieve it again before retrying."));
    }
}
