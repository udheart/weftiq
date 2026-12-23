package com.weftiq.server.api;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.weftiq.core.exception.ErrorCode;
import com.weftiq.core.exception.WeftiqException;
import com.weftiq.web.api.GlobalExceptionHandler;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

class GlobalExceptionHandlerTests {

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(new DummyErrorController())
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    void businessErrorCodeReturnsMatchingStatusAndCode() throws Exception {
        mockMvc.perform(get("/test/reply-window"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("REPLY_WINDOW_EXPIRED"))
                .andExpect(jsonPath("$.message").value("已超出外部平台允许的回复时间窗口"));
    }

    @Test
    void customPluginErrorCodeIsPreserved() throws Exception {
        mockMvc.perform(get("/test/plugin-error"))
                .andExpect(status().isBadGateway())
                .andExpect(jsonPath("$.code").value("WECHAT_TOKEN_INVALID"))
                .andExpect(jsonPath("$.message").value("微信访问令牌已过期"));
    }

    @Test
    void unexpectedExceptionHidesInternalDetails() throws Exception {
        mockMvc.perform(get("/test/unexpected"))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.code").value("INTERNAL_ERROR"))
                .andExpect(jsonPath("$.message").value("系统内部异常，请稍后重试"));
    }

    @RestController
    static class DummyErrorController {

        @GetMapping("/test/reply-window")
        void replyWindow() {
            throw new WeftiqException(ErrorCode.REPLY_WINDOW_EXPIRED);
        }

        @GetMapping("/test/plugin-error")
        void pluginError() {
            throw new WeftiqException("WECHAT_TOKEN_INVALID", 502, "微信访问令牌已过期");
        }

        @GetMapping("/test/unexpected")
        void unexpected() {
            throw new RuntimeException("sensitive-internal-detail");
        }
    }
}
