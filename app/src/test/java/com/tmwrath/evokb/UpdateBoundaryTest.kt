package com.tmwrath.evokb
import org.junit.*
import java.io.File
class UpdateBoundaryTest {
    @Test fun offlineUpdates() {
        val manifest = File("src/main/AndroidManifest.xml").readText()
        Assert.assertFalse(manifest.contains("android.permission.INTERNET"))
        Assert.assertFalse(manifest.contains("REQUEST_INSTALL_PACKAGES"))
        val page = File("src/main/java/com/tmwrath/evokb/MainActivity.kt").readText()
        Assert.assertTrue(page.contains("com.tmwrath.tmw.UpdateActivity"))
        Assert.assertTrue(page.contains("https://github.com/TMWrath/EvoKB/releases"))
    }
}
