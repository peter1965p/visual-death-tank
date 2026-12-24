package com.paeffgen.vdtank

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class UpdateTest {
    private fun release(tag: String) = JSONObject(
        """{"tag_name":"$tag","assets":[{"name":"SHA256SUMS.txt","browser_download_url":"u1","size":10},
           {"name":"VisualDeathTank.apk","browser_download_url":"u2","size":2048}]}"""
    )

    @Test
    fun neuereVersionLiefertDieApk() {
        val neu = Update.auswaehlen(release("v0.3.0"), "0.2.0")
        assertEquals(Neu("0.3.0", "u2", 2048), neu)
    }

    @Test
    fun gleicheOderAlteVersionIstNichtsNeues() {
        assertNull(Update.auswaehlen(release("v0.2.0"), "0.2.0"))
        assertNull(Update.auswaehlen(release("v0.1.0"), "0.2.0"))
    }

    @Test
    fun ohneApkImReleaseGibtEsNichts() {
        val ohne = JSONObject("""{"tag_name":"v9.0.0","assets":[{"name":"x.txt","browser_download_url":"u","size":1}]}""")
        assertNull(Update.auswaehlen(ohne, "0.2.0"))
    }
}
