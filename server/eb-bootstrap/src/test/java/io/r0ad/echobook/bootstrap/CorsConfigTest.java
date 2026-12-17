package io.r0ad.echobook.bootstrap;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class CorsConfigTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void preflightFromTrustedDesktopOriginIsAllowed() throws Exception {
        mockMvc.perform(options("/api/v1/books")
                        .header("Origin", "http://tauri.localhost")
                        .header("Access-Control-Request-Method", "POST")
                        .header("Access-Control-Request-Headers", "content-type,x-demo-user"))
                .andExpect(status().isOk())
                .andExpect(header().string("Access-Control-Allow-Origin", "http://tauri.localhost"))
                .andExpect(header().string("Access-Control-Allow-Methods",
                        org.hamcrest.Matchers.containsString("POST")));
    }

    @Test
    void responseExposesRequestAndPreviewHeaders() throws Exception {
        mockMvc.perform(get("/api/v1/meta").header("Origin", "http://tauri.localhost"))
                .andExpect(status().isOk())
                .andExpect(header().string("Access-Control-Allow-Origin", "http://tauri.localhost"))
                .andExpect(header().string("Access-Control-Expose-Headers",
                        org.hamcrest.Matchers.containsString("X-Request-Id")))
                .andExpect(header().string("Access-Control-Expose-Headers",
                        org.hamcrest.Matchers.containsString("X-Preview-Pages")))
                .andExpect(header().string("Access-Control-Expose-Headers",
                        org.hamcrest.Matchers.containsString("X-Preview-Unoutlined-Stories")));
    }

    @Test
    void untrustedOriginGetsNoAllowOriginHeader() throws Exception {
        // Spring 的 CORS 校验会直接拒绝未放行来源（403），且不带放行头。
        mockMvc.perform(get("/api/v1/meta").header("Origin", "https://evil.example"))
                .andExpect(status().isForbidden())
                .andExpect(header().doesNotExist("Access-Control-Allow-Origin"));
    }

    @Test
    void preflightAllowsPutForConfirmingFinalCopy() throws Exception {
        mockMvc.perform(options("/api/v1/books/book-1/stories/story-1/final")
                        .header("Origin", "http://127.0.0.1:5173")
                        .header("Access-Control-Request-Method", "PUT")
                        .header("Access-Control-Request-Headers", "authorization,content-type"))
                .andExpect(status().isOk())
                .andExpect(header().string("Access-Control-Allow-Origin", "http://127.0.0.1:5173"))
                .andExpect(header().string("Access-Control-Allow-Methods",
                        org.hamcrest.Matchers.containsString("PUT")));
    }

    @Test
    void preflightAllowsDeleteForRemovingABookMember() throws Exception {
        mockMvc.perform(options("/api/v1/books/book-1/members/user-2")
                        .header("Origin", "http://tauri.localhost")
                        .header("Access-Control-Request-Method", "DELETE")
                        .header("Access-Control-Request-Headers", "authorization,content-type"))
                .andExpect(status().isOk())
                .andExpect(header().string("Access-Control-Allow-Origin", "http://tauri.localhost"))
                .andExpect(header().string("Access-Control-Allow-Methods",
                        org.hamcrest.Matchers.containsString("DELETE")));
    }

    @Test
    void preflightAllowsDeleteForTrashedBookPermanentDeletion() throws Exception {
        mockMvc.perform(options("/api/v1/books/book-1")
                        .header("Origin", "http://tauri.localhost")
                        .header("Access-Control-Request-Method", "DELETE")
                        .header("Access-Control-Request-Headers", "authorization"))
                .andExpect(status().isOk())
                .andExpect(header().string("Access-Control-Allow-Origin", "http://tauri.localhost"))
                .andExpect(header().string("Access-Control-Allow-Methods",
                        org.hamcrest.Matchers.containsString("DELETE")));
    }

    @Test
    void preflightAllowsDeleteForRevokingInvitesFromTheWebApp() throws Exception {
        mockMvc.perform(options("/api/v1/books/book-1/capture-invites/invite-1")
                        .header("Origin", "http://127.0.0.1:5173")
                        .header("Access-Control-Request-Method", "DELETE")
                        .header("Access-Control-Request-Headers", "authorization"))
                .andExpect(status().isOk())
                .andExpect(header().string("Access-Control-Allow-Origin", "http://127.0.0.1:5173"))
                .andExpect(header().string("Access-Control-Allow-Methods",
                        org.hamcrest.Matchers.containsString("DELETE")));
    }

    @Test
    void preflightAllowsDeleteForRevokingShareLinks() throws Exception {
        mockMvc.perform(options("/api/v1/books/book-1/share-links/share-1")
                        .header("Origin", "http://127.0.0.1:5173")
                        .header("Access-Control-Request-Method", "DELETE")
                        .header("Access-Control-Request-Headers", "authorization"))
                .andExpect(status().isOk())
                .andExpect(header().string("Access-Control-Allow-Origin", "http://127.0.0.1:5173"))
                .andExpect(header().string("Access-Control-Allow-Methods",
                        org.hamcrest.Matchers.containsString("DELETE")));
    }
}
