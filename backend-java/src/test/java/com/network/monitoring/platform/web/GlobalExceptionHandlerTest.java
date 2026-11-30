package com.network.monitoring.platform.web;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

class GlobalExceptionHandlerTest {
    @RestController static class InputController {
        @PostMapping("/test") Map<String, Object> test(@RequestBody Map<String, Object> body) { return body; }
    }
    @Test void malformedJsonIsAClientErrorWithSafeMessage() throws Exception {
        var mvc = MockMvcBuilders.standaloneSetup(new InputController()).setControllerAdvice(new GlobalExceptionHandler()).build();
        mvc.perform(post("/test").contentType(MediaType.APPLICATION_JSON).content("{"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Request body is missing or invalid."));
    }
}
