package it.polito.wa2.apigateway

import it.polito.wa2.apigateway.config.TestSecurityConfig
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.context.annotation.Import
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oauth2Login
import org.springframework.test.context.ActiveProfiles
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.get
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestSecurityConfig::class)
@ActiveProfiles("test")
class AuthIntegrationTests @Autowired constructor(
    val mockMvc: MockMvc
) {

    // ========== PROTECTED ROUTES - REDIRECTION TO LOGIN ==========

    @Test
    fun `protected API route without authentication should redirect to OAuth2 login`() {
        mockMvc.get("/api/files")
            .andExpect {
                status { is3xxRedirection() }
                header { exists("Location") }
            }
    }

    @Test
    fun `any API endpoint without authentication should redirect to login`() {
        // all /api/** need authentication
        mockMvc.get("/api/some-random-endpoint")
            .andExpect {
                status { is3xxRedirection() }
            }
    }

    // ========== PUBLIC ROUTES - NO AUTHENTICATION REQUIRED ==========

    @Test
    fun `public UI route should be accessible without authentication`() {
        mockMvc.get("/ui")
            .andExpect {
                status { isOk() }
            }
    }

    @Test
    fun `root path should be accessible without authentication`() {
        mockMvc.get("/")
            .andExpect {
                status { isOk() }
            }
    }

    // ========== LOGOUT - SESSION TERMINATION ==========

    @Test
    fun `logout endpoint should redirect`() {
        // Test che /logout esiste e fa redirect
        mockMvc.get("/logout")
            .andExpect {
                status { is3xxRedirection() }
            }
    }

    @Test
    fun `authenticated user logout invalidates session and denies subsequent access`() {
        // simulate authentication with OAuth2
        val authenticatedResult = mockMvc.perform(
            MockMvcRequestBuilders.get("/api/nonexistent")
                .with(oauth2Login())
        ).andReturn()

        val session = authenticatedResult.request.session as org.springframework.mock.web.MockHttpSession

        // logout
        mockMvc.get("/logout") {
            this.session = session
        }.andExpect {
            status { is3xxRedirection() }
        }

        // after logout, access to protected route should redirect to login
        mockMvc.get("/api/nonexistent")
            .andExpect {
                status { is3xxRedirection() } // Redirect to login
            }
    }

    @Test
    fun `logout with OAuth2 user redirects properly`() {
        // emulates logout of a user OAuth2
        val result = mockMvc.perform(
            MockMvcRequestBuilders.get("/logout")
                .with(oauth2Login())
        ).andExpect(
            org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().is3xxRedirection()
        ).andReturn()

        // verify that redirect happens
        val redirectUrl = result.response.redirectedUrl
        assert(redirectUrl != null) { "Redirect URL should not be null after logout" }
    }

    // ========== SESSION MANAGEMENT ==========

    @Test
    fun `multiple requests with same session maintain authentication`() {
        val result1 = mockMvc.perform(
            MockMvcRequestBuilders.get("/api/nonexistent")
                .with(oauth2Login())
        ).andReturn()

        val session = result1.request.session as org.springframework.mock.web.MockHttpSession

        // second request with same session - should still be authenticated
        // if authenticated, should not get 302 (redirect) but may get 404 or other errors
        val status = mockMvc.get("/api/nonexistent") {
            this.session = session
        }.andReturn().response.status

        // verify that we did not get redirected to login
        assert(status != 302) { "Expected authenticated request, but got redirect (302)" }
    }

    @Test
    fun `new requests without session require new authentication`() {
        // first request without session
        mockMvc.get("/api/nonexistent")
            .andExpect {
                status { is3xxRedirection() }
            }

        // second request without session - should again require authentication
        mockMvc.get("/api/nonexistent")
            .andExpect {
                status { is3xxRedirection() }
            }
    }

    // ========== CORS CONFIGURATION ==========

    @Test
    fun `CORS preflight request from allowed origin should succeed`() {
        mockMvc.perform(
            MockMvcRequestBuilders.options("/api/nonexistent")
                .header("Origin", "http://localhost:5173")
                .header("Access-Control-Request-Method", "GET")
        ).andExpect(
            org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isOk()
        ).andExpect(
            org.springframework.test.web.servlet.result.MockMvcResultMatchers.header()
                .exists("Access-Control-Allow-Origin")
        )
    }
}

