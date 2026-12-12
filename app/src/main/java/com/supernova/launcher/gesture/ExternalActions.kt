package com.supernova.launcher.gesture

// Launcher actions other apps can start: an edge-gesture app, Tasker, a Quick
// Settings tile app, the Search shortcut on Supernova's icon, or a shortcut
// made with the Supernova actions picker (ActionShortcutActivity). One
// intent action per launcher action, answered by LauncherActivity, which
// comes to front as the home screen and runs it there.
//
// Any app can send these, so only actions that open one of the launcher's
// own surfaces are offered: nothing that locks the screen, changes a
// setting or launches something else. The manifest's filter on
// LauncherActivity lists the same actions (ExternalActionsTest checks).
object ExternalActions {

    const val PREFIX = "com.supernova.launcher.action."

    // Text to open search with. SearchManager.QUERY's key, the one Tasker
    // and gesture apps already offer for a search intent.
    const val EXTRA_QUERY = "query"

    val offered: List<GestureAction> = listOf(
        GestureAction.OPEN_SEARCH,
        GestureAction.OPEN_DRAWER,
        GestureAction.OPEN_FEED,
        GestureAction.EXPAND_NOTIFICATIONS,
        GestureAction.DEFAULT_PAGE,
        GestureAction.DESKTOP_PREVIEWS
    )

    fun intentAction(action: GestureAction): String = PREFIX + action.name

    // What an incoming intent asks for, or null when it isn't one of these
    // (a Home press, a launch from the drawer). Search with a query runs
    // that query, as a pinned recent search does.
    fun binding(intentAction: String?, query: String?): GestureBinding? {
        val action = offered.firstOrNull { intentAction == intentAction(it) } ?: return null
        return if (action == GestureAction.OPEN_SEARCH && !query.isNullOrBlank()) {
            GestureBinding(GestureAction.SEARCH_QUERY, query)
        } else {
            GestureBinding(action)
        }
    }
}
