package `in`.enterweb.slinger.feature.pulse

import `in`.enterweb.slinger.feature.pulse.engine.OuiVendorLookup
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

class OuiVendorLookupTest {

    private lateinit var ouiLookup: OuiVendorLookup

    @Before
    fun setUp() {
        ouiLookup = OuiVendorLookup()
    }

    @Test
    fun testKnownVendors() {
        assertEquals("Cisco Systems", ouiLookup.resolveVendor("00:00:0C:12:34:56"))
        assertEquals("Ubiquiti Networks", ouiLookup.resolveVendor("04:18:D6:AA:BB:CC"))
        assertEquals("Apple", ouiLookup.resolveVendor("70:3A:0E:9F:12:44"))
        assertEquals("Raspberry Pi Foundation", ouiLookup.resolveVendor("B8:27:EB:11:22:33"))
        assertEquals("MikroTik", ouiLookup.resolveVendor("00:0C:42:33:44:55"))
        assertEquals("Synology", ouiLookup.resolveVendor("00:11:32:55:66:77"))
    }

    @Test
    fun testUnknownVendor() {
        assertEquals("Unknown Vendor", ouiLookup.resolveVendor("99:88:77:66:55:44"))
    }

    @Test
    fun testNullOrBlank() {
        assertNull(ouiLookup.resolveVendor(null))
        assertNull(ouiLookup.resolveVendor(""))
        assertNull(ouiLookup.resolveVendor("   "))
    }
}
