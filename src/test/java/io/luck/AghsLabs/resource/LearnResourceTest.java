package io.luck.AghsLabs.resource;

import io.luck.AghsLabs.resource.exceptions.ResourceExceptionHandler;
import io.luck.AghsLabs.service.LearnService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.List;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class LearnResourceTest {

    private final LearnService service = mock(LearnService.class);
    private final MockMvc mvc = MockMvcBuilders.standaloneSetup(new LearnResource(service))
            .setControllerAdvice(new ResourceExceptionHandler(List.of()))
            .build();

    @ParameterizedTest
    @ValueSource(strings = {"", "?position=1&heroId=2", "?position=0", "?position=6", "?heroId=0", "?position=mid"})
    void invalidParametersAreRejected(String query) throws Exception {
        mvc.perform(get("/learn/pro-matches" + query)).andExpect(status().isBadRequest());

        verifyNoInteractions(service);
    }

    @Test
    void emptyResultIsNotAnError() throws Exception {
        mvc.perform(get("/learn/pro-matches?position=5")).andExpect(status().isOk()).andExpect(content().json("[]"));
        verify(service).getProMatchesByPosition(5);

        mvc.perform(get("/learn/pro-matches?heroId=8")).andExpect(status().isOk());
        verify(service).getProMatchesByHero(8L);
    }
}
