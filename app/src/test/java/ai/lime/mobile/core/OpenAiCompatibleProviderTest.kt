package ai.lime.mobile.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class OpenAiCompatibleProviderTest {
    @Test fun rejectsEndpointWithoutScheme() {
        assertThrows(IllegalArgumentException::class.java) {
            OpenAiCompatibleProvider("example.com/v1", "model", "secret")
        }
    }

    @Test fun rejectsNonHttpsEndpoint() {
        assertThrows(IllegalArgumentException::class.java) {
            OpenAiCompatibleProvider("http://example.com/v1", "model", "secret")
        }
    }

    @Test fun rejectsBlankModel() {
        assertThrows(IllegalArgumentException::class.java) {
            OpenAiCompatibleProvider("https://example.com/v1", " ", "secret")
        }
    }

    @Test fun rejectsBlankApiKey() {
        assertThrows(IllegalArgumentException::class.java) {
            OpenAiCompatibleProvider("https://example.com/v1", "model", " ")
        }
    }

    @Test fun rejectsEmbeddedCredentials() {
        assertThrows(IllegalArgumentException::class.java) {
            OpenAiCompatibleProvider("https://user:pass@example.com/v1", "model", "secret")
        }
    }

    @Test fun rejectsEndpointQueryParameters() {
        assertThrows(IllegalArgumentException::class.java) {
            OpenAiCompatibleProvider("https://example.com/v1?token=oops", "model", "secret")
        }
    }

    @Test fun acceptsHttpsCompatibleEndpoint() {
        val provider = OpenAiCompatibleProvider("https://example.com/v1", "model", "secret")
        assertEquals("openai-compatible", provider.id)
    }
}
