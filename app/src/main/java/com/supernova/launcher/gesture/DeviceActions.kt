package com.supernova.launcher.gesture

// Device-control actions offered in the gesture pickers, the home button, and
// the home-screen action icons. Kept apart so upstream's action lists each
// take one line for them (GestureAction, ActionRunner, ActionIcons, EnumLabels,
// ActionShortcut, PermissionPrompts); execution lives in ui/DeviceActionRunner.
object DeviceActions {

    val actions: List<GestureAction> = listOf(
        GestureAction.FLASHLIGHT,
        GestureAction.SCREENSHOT,
        GestureAction.POWER_MENU,
        GestureAction.OPEN_CAMERA,
        GestureAction.MEDIA_PLAY_PAUSE,
        GestureAction.MEDIA_NEXT,
        GestureAction.MEDIA_PREVIOUS,
        GestureAction.VOLUME_PANEL,
        GestureAction.SHOW_ALARMS,
        GestureAction.LOCKED_APPS
    )

    // Only the accessibility service can perform these.
    val needAccessibility: Set<GestureAction> = setOf(GestureAction.SCREENSHOT, GestureAction.POWER_MENU)
}
