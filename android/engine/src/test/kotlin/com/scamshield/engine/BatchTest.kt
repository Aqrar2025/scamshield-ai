package com.scamshield.engine

import org.junit.Assert.assertEquals
import org.junit.Test

class BatchTest {
    @Test fun linksAreSplitAtCommasSpacesAndLines() {
        assertEquals(listOf("https://a.com/x", "b.my", "www.c.org/p?q=1"), Batch.links("https://a.com/x, b.my,www.c.org/p?q=1"))
        assertEquals(listOf("a.com", "b.com", "c.com"), Batch.links("a.com\nb.com c.com,\n"))
        assertEquals(listOf("a.com"), Batch.links(" a.com , a.com,, "))
    }
    @Test fun commaInsideOneAddressIsKept() {
        assertEquals(listOf("https://maps.example.com/@3.139,101.6869,15z"), Batch.links("https://maps.example.com/@3.139,101.6869,15z"))
        assertEquals(listOf("https://a.com/list?id=1,2,3", "b.com/x"), Batch.links("https://a.com/list?id=1,2,3,b.com/x"))
    }
    @Test fun numbersKeepTheirSpacesAndSigns() {
        assertEquals(listOf("012-345 6789", "+65 6123 4567", "+44 7911 123456"), Batch.phones("012-345 6789, +65 6123 4567\n+44 7911 123456,"))
        assertEquals(emptyList<String>(), Batch.phones(" , ,"))
    }
}
