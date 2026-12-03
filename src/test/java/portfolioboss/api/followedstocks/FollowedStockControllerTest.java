package portfolioboss.api.followedstocks;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.web.server.ResponseStatusException;

import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * The star's two endpoints (RECOMMENDATIONS_FINVIZ_TODO.md, session 5) with the service mocked: the status codes, the
 * messages and the JSON-only rule. What gets stored is tested in {@code FollowedStockWriteServiceTest}.
 */
@WebMvcTest(FollowedStockController.class)
class FollowedStockControllerTest {

    private static final long LISTED_STOCK_ID = 17;
    private static final long FOLLOWED_STOCK_ID = 5;

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private FollowedStockWriteService followedStockWriteService;

    @Test
    void followsAStockAndAnswers201WithItsId() throws Exception {
        given(followedStockWriteService.follow(LISTED_STOCK_ID)).willReturn(FOLLOWED_STOCK_ID);

        postFollow("""
                {"listedStockId": 17}""")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.followedStockId").value(FOLLOWED_STOCK_ID));
    }

    @Test
    void refusesARequestWithoutTheStock() throws Exception {
        postFollow("{}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("listedStockId: must not be null"));
        verifyNoInteractions(followedStockWriteService);
    }

    @Test
    void answers409WithTheReasonForAStockFollowedAlready() throws Exception {
        given(followedStockWriteService.follow(anyLong()))
                .willThrow(new ResponseStatusException(HttpStatus.CONFLICT, "VELQ is followed already."));

        postFollow("""
                {"listedStockId": 17}""")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("VELQ is followed already."));
    }

    @Test
    void answers404ForAnUnknownStockOfTheLists() throws Exception {
        given(followedStockWriteService.follow(anyLong()))
                .willThrow(new ResponseStatusException(HttpStatus.NOT_FOUND, "No stock of the lists with id 17."));

        postFollow("""
                {"listedStockId": 17}""")
                .andExpect(status().isNotFound());
    }

    @Test
    void refusesACrossSiteTextPostWith415() throws Exception {
        mockMvc.perform(post("/api/followed-stocks").header("Origin", "https://evil.example")
                        .contentType(MediaType.TEXT_PLAIN).content("""
                                {"listedStockId": 17}"""))
                .andExpect(status().isUnsupportedMediaType());
        verifyNoInteractions(followedStockWriteService);
    }

    @Test
    void stopsFollowingAndAnswers204() throws Exception {
        mockMvc.perform(delete("/api/followed-stocks/" + FOLLOWED_STOCK_ID))
                .andExpect(status().isNoContent());
        then(followedStockWriteService).should().stopFollowing(FOLLOWED_STOCK_ID);
    }

    @Test
    void answers404ForAnUnknownFollowedStock() throws Exception {
        willThrow(new ResponseStatusException(HttpStatus.NOT_FOUND, "No followed stock with id 5."))
                .given(followedStockWriteService).stopFollowing(FOLLOWED_STOCK_ID);

        mockMvc.perform(delete("/api/followed-stocks/" + FOLLOWED_STOCK_ID))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("No followed stock with id 5."));
    }

    @Test
    void answersNoOtherMethod() throws Exception {
        mockMvc.perform(get("/api/followed-stocks")).andExpect(status().isMethodNotAllowed());
        mockMvc.perform(put("/api/followed-stocks/" + FOLLOWED_STOCK_ID)).andExpect(status().isMethodNotAllowed());
        verifyNoInteractions(followedStockWriteService);
    }

    private ResultActions postFollow(String body) throws Exception {
        return mockMvc.perform(post("/api/followed-stocks").contentType(MediaType.APPLICATION_JSON).content(body));
    }
}
