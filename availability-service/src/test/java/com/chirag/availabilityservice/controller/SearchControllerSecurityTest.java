package com.chirag.availabilityservice.controller;

import com.chirag.availabilityservice.exception.IndexUnavailableException;
import com.chirag.availabilityservice.search.SearchResponse;
import com.chirag.availabilityservice.search.SearchService;
import com.chirag.common.security.CommonSecurityAutoConfiguration;
import com.chirag.common.security.JwtIssuer;
import com.chirag.common.security.Role;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// Who may search, with real tokens and the real security filter chain. The search service is a mock.
@WebMvcTest(SearchController.class)
@Import(CommonSecurityAutoConfiguration.class)
@TestPropertySource(properties = "app.security.jwt.secret=" + TestTokens.SECRET)
class SearchControllerSecurityTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private JwtIssuer issuer;
    @MockBean
    private SearchService searchService;

    private String token(Role role) {
        return TestTokens.bearer(issuer, role, role == Role.PATIENT ? UUID.randomUUID() : null, role == Role.PHARMACY ? UUID.randomUUID() : null);
    }

    private static org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder search() {
        return get("/api/v1/search/pharmacies").param("drugKey", "paracetamol:650mg:tablet")
                .param("latitude", "19.05").param("longitude", "72.83");
    }

    @Test
    void noToken_aForgedToken_andAnExpiredToken_are401() throws Exception {
        mockMvc.perform(search()).andExpect(status().isUnauthorized());
        mockMvc.perform(search().header("Authorization", TestTokens.bearerFromAnotherSecret())).andExpect(status().isUnauthorized());
        mockMvc.perform(search().header("Authorization", TestTokens.bearerThatHasExpired())).andExpect(status().isUnauthorized());
    }

    @Test
    void anyLoggedInRole_mayAsk() throws Exception {
        when(searchService.search(anyString(), anyDouble(), anyDouble(), anyDouble()))
                .thenReturn(new SearchResponse("READY", 5, 0, List.of()));

        for (Role role : new Role[]{Role.PATIENT, Role.PHARMACY, Role.ADMIN}) {
            mockMvc.perform(search().header("Authorization", token(role)))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.indexStatus").value("READY"));
        }
    }

    @Test
    void drugKeyLatitudeAndLongitudeAreRequired_andNumbersMustBeNumbers() throws Exception {
        mockMvc.perform(get("/api/v1/search/pharmacies").param("latitude", "19.05").param("longitude", "72.83")
                .header("Authorization", token(Role.PATIENT))).andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/v1/search/pharmacies").param("drugKey", "x:1mg:tablet").param("latitude", "north").param("longitude", "72.83")
                .header("Authorization", token(Role.PATIENT))).andExpect(status().isBadRequest());
    }

    @Test
    void whenRedisIsDown_theAnswerIs503WithRetryAfter_neverAnEmptyList() throws Exception {
        when(searchService.search(anyString(), anyDouble(), anyDouble(), anyDouble()))
                .thenThrow(new IndexUnavailableException("Redis did not answer", null));

        mockMvc.perform(search().header("Authorization", token(Role.PATIENT)))
                .andExpect(status().isServiceUnavailable()).andExpect(header().string("Retry-After", "30"));
    }
}
