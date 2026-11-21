package com.clarityboost.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

class FileProviderIntegrityUnitTest {

    @Test
    fun verifyAndroidManifestDeclaresSingleCanonicalFileProvider() {
        val manifestFile = File("src/main/AndroidManifest.xml")
        assertTrue("AndroidManifest.xml must exist", manifestFile.exists())

        val docBuilder = DocumentBuilderFactory.newInstance().newDocumentBuilder()
        val doc = docBuilder.parse(manifestFile)
        val providerNodes = doc.getElementsByTagName("provider")

        var fileProviderCount = 0
        var fileProviderAuthority: String? = null

        for (i in 0 until providerNodes.length) {
            val element = providerNodes.item(i) as Element
            val name = element.getAttribute("android:name")
            if (name == "androidx.core.content.FileProvider") {
                fileProviderCount++
                fileProviderAuthority = element.getAttribute("android:authorities")
            }
        }

        assertEquals("Exactly one FileProvider must be declared in AndroidManifest.xml", 1, fileProviderCount)
        assertEquals("FileProvider authority must be canonical \${applicationId}.fileprovider", "\${applicationId}.fileprovider", fileProviderAuthority)
    }

    @Test
    fun verifyFilePathsXmlDeclaresAllRequiredPathMappings() {
        val filePathsXml = File("src/main/res/xml/file_paths.xml")
        assertTrue("file_paths.xml must exist", filePathsXml.exists())

        val docBuilder = DocumentBuilderFactory.newInstance().newDocumentBuilder()
        val doc = docBuilder.parse(filePathsXml)
        val root = doc.documentElement
        assertEquals("Root element must be paths", "paths", root.nodeName)

        val cachePaths = root.getElementsByTagName("cache-path")
        val filesPaths = root.getElementsByTagName("files-path")

        val pathMappings = mutableMapOf<String, String>()
        for (i in 0 until cachePaths.length) {
            val elem = cachePaths.item(i) as Element
            pathMappings[elem.getAttribute("name")] = elem.getAttribute("path")
        }
        for (i in 0 until filesPaths.length) {
            val elem = filesPaths.item(i) as Element
            pathMappings[elem.getAttribute("name")] = elem.getAttribute("path")
        }

        assertTrue("Must include camera_photos cache-path mapping", pathMappings.containsKey("camera_photos"))
        assertEquals("camera_photos must point to pictures/", "pictures/", pathMappings["camera_photos"])

        assertTrue("Must include share_watermarks cache-path mapping", pathMappings.containsKey("share_watermarks"))
        assertEquals("share_watermarks must point to share_watermarks/", "share_watermarks/", pathMappings["share_watermarks"])

        assertTrue("Must include files files-path mapping", pathMappings.containsKey("files"))
        assertEquals("files must point to .", ".", pathMappings["files"])
    }

    @Test
    fun verifyNoLegacyProviderAuthorityInSourceCode() {
        val srcDir = File("src/main/java")
        assertTrue("src/main/java must exist", srcDir.exists())

        val kotlinFiles = srcDir.walkTopDown().filter { it.extension == "kt" }.toList()
        assertTrue("Source files must be discovered", kotlinFiles.isNotEmpty())

        val legacyOccurrences = mutableListOf<String>()
        val canonicalOccurrences = mutableListOf<String>()

        for (file in kotlinFiles) {
            val lines = file.readLines()
            lines.forEachIndexed { lineIdx, text ->
                if (text.contains(".provider\"") && !text.contains(".fileprovider\"")) {
                    legacyOccurrences.add("${file.name}:${lineIdx + 1}: $text")
                }
                if (text.contains(".fileprovider\"")) {
                    canonicalOccurrences.add("${file.name}:${lineIdx + 1}")
                }
            }
        }

        assertTrue(
            "Legacy .provider references found: $legacyOccurrences",
            legacyOccurrences.isEmpty()
        )
        assertTrue(
            "At least one canonical .fileprovider reference must exist",
            canonicalOccurrences.isNotEmpty()
        )
    }
}
