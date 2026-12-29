package `in`.enterweb.slinger.core.sessions

import `in`.enterweb.slinger.core.sessions.model.EntityClipboardParser
import `in`.enterweb.slinger.core.sessions.model.NetworkEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class EntityClipboardParserTest {

    @Test
    fun testParseIpv4AndCidr() {
        val text = "Subnet 10.0.10.0/24 with gateway 10.0.10.1 and DNS 8.8.8.8"
        val entities = EntityClipboardParser.parseText(text)

        assertTrue(entities.any { it is NetworkEntity.Cidr && it.rawValue == "10.0.10.0/24" })
        assertTrue(entities.any { it is NetworkEntity.Ipv4 && it.rawValue == "10.0.10.1" })
        assertTrue(entities.any { it is NetworkEntity.Ipv4 && it.rawValue == "8.8.8.8" })
    }

    @Test
    fun testParseMacAddress() {
        val text = "ARP table entry: 00:1A:2B:3C:4D:5E on wlan0"
        val entities = EntityClipboardParser.parseText(text)

        assertEquals(1, entities.size)
        assertTrue(entities[0] is NetworkEntity.MacAddress)
        assertEquals("00:1A:2B:3C:4D:5E", entities[0].rawValue)
    }

    @Test
    fun testParseDomainAndAsn() {
        val text = "Query cloudflare.com routed through AS13335"
        val entities = EntityClipboardParser.parseText(text)

        assertTrue(entities.any { it is NetworkEntity.Domain && it.rawValue == "cloudflare.com" })
        assertTrue(entities.any { it is NetworkEntity.Asn && it.rawValue == "AS13335" })
    }
}
