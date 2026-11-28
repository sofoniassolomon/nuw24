package et.digihealth.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Plain JVM tests (no phone needed): ./gradlew testDebugUnitTest */
class PureLogicTest {
    @Test
    fun serverAddressesMustBeHttpsExceptTheEmulatorHost() {
        assertEquals("https://example.org", Prefs.normalizeServer("example.org"))
        assertEquals("https://example.org:8443", Prefs.normalizeServer(" https://Example.org:8443/ "))
        assertEquals("http://10.0.2.2:8000", Prefs.normalizeServer("http://10.0.2.2:8000/"))
        assertNull(Prefs.normalizeServer("http://example.org"))
        assertNull(Prefs.normalizeServer("ftp://example.org"))
        assertNull(Prefs.normalizeServer(""))
        assertNull(Prefs.normalizeServer("https://exa mple.org"))
    }

    @Test
    fun onlyPathsOnTheServerAreFollowed() {
        assertEquals("/lab/", safePath("/lab/"))
        assertEquals("/", safePath("//evil.example/x"))
        assertEquals("/", safePath("https://evil.example/"))
        assertEquals("/notifications/", safePath("javascript:alert(1)", "/notifications/"))
    }

    @Test
    fun menuSelectionPrefersTheMostSpecificPage() {
        assertTrue(pathUnder("/lab/orders/5/", "/lab/orders/"))
        assertTrue(pathUnder("/lab/orders", "/lab/orders/"))
        assertFalse(pathUnder("/lab/orders-old/", "/lab/orders/"))
        assertTrue(pathUnder("/", "/"))
        assertFalse(pathUnder("/lab/", "/"))
    }

    @Test
    fun pageTitlesLoseTheSiteName() {
        assertEquals("Verify a prescription", cleanTitle("Verify a prescription · DigiHealth"))
        assertEquals("Wards", cleanTitle(" Wards "))
    }

    @Test
    fun readableTextColour() {
        // light backgrounds get dark text, dark ones get white
        assertEquals(androidx.compose.ui.graphics.Color.White, onColor(androidx.compose.ui.graphics.Color(0xFF134F96)))
        assertTrue(onColor(androidx.compose.ui.graphics.Color(0xFF20C4BB)) != androidx.compose.ui.graphics.Color.White)
    }
}
