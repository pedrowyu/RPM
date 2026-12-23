package com.pedrowyu.rpm.data

import org.junit.Assert.*
import org.junit.Test

class GamePresenceStoreTest {
    @Test fun validatesCaller() {
        assertTrue(GamePresenceStore.authorizedPackage("game.one", listOf("game.one"), setOf("game.one")))
        assertFalse(GamePresenceStore.authorizedPackage("game.one", listOf("game.two"), setOf("game.one")))
        assertFalse(GamePresenceStore.authorizedPackage("game.one", listOf("game.one"), emptySet()))
        assertFalse(GamePresenceStore.authorizedPackage("game.one", listOf("game.one","game.two"), setOf("game.one")))
    }
    @Test fun expires() {
        var now = 10L
        val store = GamePresenceStore(now = { now })
        val r = GamePresenceStore.report("Arena","Ranked","Round 2",2,5,"match-1")!!
        store.put("game.one",r)
        now += 20_000
        store.put("game.one",r)
        now += 29_999
        assertEquals(r,store.get("game.one"))
        now++
        assertNull(store.get("game.one"))
    }
    @Test fun validatesProgress() {
        assertNull(GamePresenceStore.report(null,null,null,10,5,null))
        val r = GamePresenceStore.report("a".repeat(1000),"Ranked",null,3,5,"bad nonce!")!!
        assertEquals(60,r.details!!.length)
        assertEquals("Ranked · 3/5",r.state)
        assertNull(r.session)
    }
}
