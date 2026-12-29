package io.luck.AghsLabs.resource;

import io.luck.AghsLabs.model.Enums.LearningRole;
import io.luck.AghsLabs.model.Enums.LearningType;
import io.luck.AghsLabs.model.dtos.LearningDtos.LearningRequest;
import io.luck.AghsLabs.model.dtos.LearningDtos.PlayerLearning;
import io.luck.AghsLabs.service.UserLearningService;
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
class UserLearningResourceTest {

    @Autowired
    private WebApplicationContext context;
    @MockitoBean
    private UserLearningService service;
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.webAppContextSetup(context).build();
    }

    @Test
    void roleIsAdded() throws Exception {
        when(service.add(42L, new LearningRequest(LearningType.ROLE, null, LearningRole.MID)))
                .thenReturn(PlayerLearning.builder().learningId(7L).type(LearningType.ROLE).role(LearningRole.MID).build());

        mvc.perform(post("/player/42/learnings").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"type\":\"ROLE\",\"role\":\"MID\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.learningId").value(7))
                .andExpect(jsonPath("$.role").value("MID"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "{\"type\":\"ITEM\"}", "{\"type\":\"ROLE\",\"role\":\"JUNGLE\"}"})
    void unreadableBodiesAreRejected(String body) throws Exception {
        mvc.perform(post("/player/42/learnings").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(service);
    }

    @Test
    void accountMustBePositive() throws Exception {
        mvc.perform(get("/player/0/learnings")).andExpect(status().isBadRequest());
        mvc.perform(delete("/player/-1/learnings/7")).andExpect(status().isBadRequest());

        verifyNoInteractions(service);
    }

    @Test
    void browsersMayDelete() throws Exception {
        mvc.perform(delete("/player/42/learnings/7").header("Origin", "http://localhost:5173"))
                .andExpect(status().isNoContent());

        verify(service).remove(42L, 7L);
    }
}
