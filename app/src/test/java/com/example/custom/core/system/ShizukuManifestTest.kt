package com.example.custom.core.system

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

class ShizukuManifestTest {

    @Test
    fun `manifest declares the provider Shizuku uses to deliver its binder`() {
        val manifest = File("src/main/AndroidManifest.xml")
        assertTrue("AndroidManifest.xml should be readable from the app module test", manifest.isFile)

        val document = DocumentBuilderFactory.newInstance()
            .newDocumentBuilder()
            .parse(manifest)
        val providers = document.getElementsByTagName("provider")
        var shizukuProvider: org.w3c.dom.Element? = null
        for (index in 0 until providers.length) {
            val provider = providers.item(index) as org.w3c.dom.Element
            if (provider.getAttribute("android:name") == "rikka.shizuku.ShizukuProvider") {
                shizukuProvider = provider
                break
            }
        }

        assertNotNull("ShizukuProvider must be declared for pingBinder() to receive the service binder", shizukuProvider)
        assertEquals("\${applicationId}.shizuku", shizukuProvider!!.getAttribute("android:authorities"))
        assertEquals("true", shizukuProvider.getAttribute("android:exported"))
        assertEquals("false", shizukuProvider.getAttribute("android:multiprocess"))
        assertEquals(
            "android.permission.INTERACT_ACROSS_USERS_FULL",
            shizukuProvider.getAttribute("android:permission")
        )
    }
}
