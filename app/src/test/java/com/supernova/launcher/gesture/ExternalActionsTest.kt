package com.supernova.launcher.gesture

import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.w3c.dom.Element

class ExternalActionsTest {

    @Test
    fun `open search action opens search`() {
        assertEquals(
            GestureBinding(GestureAction.OPEN_SEARCH),
            ExternalActions.binding("com.supernova.launcher.action.OPEN_SEARCH", null)
        )
    }

    @Test
    fun `a query opens search with it`() {
        assertEquals(
            GestureBinding(GestureAction.SEARCH_QUERY, "weather"),
            ExternalActions.binding(ExternalActions.intentAction(GestureAction.OPEN_SEARCH), "weather")
        )
    }

    @Test
    fun `a blank query opens empty search`() {
        assertEquals(
            GestureBinding(GestureAction.OPEN_SEARCH),
            ExternalActions.binding(ExternalActions.intentAction(GestureAction.OPEN_SEARCH), "  ")
        )
    }

    @Test
    fun `the query only applies to search`() {
        assertEquals(
            GestureBinding(GestureAction.OPEN_DRAWER),
            ExternalActions.binding(ExternalActions.intentAction(GestureAction.OPEN_DRAWER), "weather")
        )
    }

    @Test
    fun `home and launcher intents are not external actions`() {
        assertNull(ExternalActions.binding("android.intent.action.MAIN", null))
        assertNull(ExternalActions.binding(null, null))
    }

    @Test
    fun `actions outside the offered set are refused`() {
        // Any app can send these: locking the screen or launching an app by
        // name must not be reachable this way.
        assertNull(ExternalActions.binding(ExternalActions.intentAction(GestureAction.LOCK_SCREEN), null))
        assertNull(ExternalActions.binding(ExternalActions.intentAction(GestureAction.LAUNCH_APP), null))
        assertNull(ExternalActions.binding(ExternalActions.PREFIX + "open_search", null))
    }

    @Test
    fun `the manifest declares exactly the offered actions`() {
        val main = listOf(File("src/main"), File("app/src/main")).first { it.isDirectory }
        val doc = DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true }
            .newDocumentBuilder().parse(File(main, "AndroidManifest.xml"))
        val actions = doc.getElementsByTagName("action")
        val declared = (0 until actions.length)
            .map { (actions.item(it) as Element).getAttributeNS(ANDROID_NS, "name") }
            .filter { it.startsWith(ExternalActions.PREFIX) }
            .sorted()
        assertEquals(ExternalActions.offered.map(ExternalActions::intentAction).sorted(), declared)
    }

    private companion object {
        const val ANDROID_NS = "http://schemas.android.com/apk/res/android"
    }
}
