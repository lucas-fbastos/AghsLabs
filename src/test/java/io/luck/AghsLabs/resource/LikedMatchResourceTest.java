package io.luck.AghsLabs.resource;

import io.luck.AghsLabs.model.dtos.LikedMatchDtos.SavedMatch;
import io.luck.AghsLabs.service.LikedMatchService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.time.Instant;
import java.util.List;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Uses the whole web setup, because browsers depend on its CORS rules. */
@SpringBootTest
@ActiveProfiles("test")
class LikedMatchResourceTest {

    private static final SavedMatch SAVED = new SavedMatch(9025128045L, Instant.parse("2026-01-01T00:00:00Z"));

    @Autowired
    private WebApplicationContext context;
    @MockitoBean
    private LikedMatchService service;
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.webAppContextSetup(context).build();
    }

    @Test
    void matchIsSavedAndListed() throws Exception {
        when(service.add(42L, 9025128045L)).thenReturn(SAVED);
        when(service.getLikedMatches(42L)).thenReturn(List.of(SAVED));

        mvc.perform(post("/player/42/liked-matches").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"matchId\":9025128045}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.matchId").value(9025128045L));
        mvc.perform(get("/player/42/liked-matches"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].matchId").value(9025128045L));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "{}", "{\"matchId\":0}", "{\"matchId\":-5}", "{\"matchId\":\"abc\"}"})
    void invalidBodiesAreRejected(String body) throws Exception {
        mvc.perform(post("/player/42/liked-matches").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(service);
    }

    @Test
    void idsMustBePositive() throws Exception {
        mvc.perform(get("/player/0/liked-matches")).andExpect(status().isBadRequest());
        mvc.perform(delete("/player/-1/liked-matches/7")).andExpect(status().isBadRequest());
        mvc.perform(delete("/player/42/liked-matches/0")).andExpect(status().isBadRequest());

        verifyNoInteractions(service);
    }

    @Test
    void browsersMayDelete() throws Exception {
        mvc.perform(delete("/player/42/liked-matches/7").header("Origin", "http://localhost:5173"))
                .andExpect(status().isNoContent());

        verify(service).remove(42L, 7L);
    }
}
