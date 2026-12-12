package com.supernova.launcher.ui

import android.view.View
import android.widget.PopupWindow
import androidx.activity.ComponentActivity
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.lifecycleScope
import com.supernova.launcher.R
import com.supernova.launcher.data.ItemType
import com.supernova.launcher.data.LaunchableApp
import com.supernova.launcher.data.LauncherItem
import com.supernova.launcher.ui.theme.Styles
import com.supernova.launcher.ui.theme.SurfaceId
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

// Nebula: the Locked apps section (AppLock): the locked apps in a folder
// card over the home screen or drawer, as the private space's are, opened
// only past the phone's lock. Its title row's Edit picks which apps are
// locked; an app held in it can be taken out. With none locked yet, the
// unlock leads straight to the picking. The card closes, and the lock comes
// back, as soon as the home screen goes away.
class LockedAppsCard(
    private val activity: ComponentActivity,
    private val viewModel: LauncherViewModel,
    private val folderPopup: FolderPopup,
    private val host: PrivateSpaceCard.Host
) {
    private var card: PopupWindow? = null
    private var appsById: Map<String, LaunchableApp> = emptyMap()

    init {
        activity.lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onStop(owner: LifecycleOwner) {
                AppLock.relock()
                card?.dismiss()
            }
        })
    }

    fun open(anchor: View?) {
        AppLock.authenticate(activity) {
            if (lockedApps().isEmpty()) pick() else show(anchor?.takeIf { it.isAttachedToWindow } ?: host.homeAnchor)
        }
    }

    // Every app but the private space's, the locked ones ticked.
    fun pick() {
        val apps = viewModel.appsForPicking() + lockedApps().values
        val unique = apps.distinctBy(viewModel::hiddenKey)
            .sortedWith(com.supernova.launcher.data.LabelOrder.by<LaunchableApp> { it.label })
        val locked = viewModel.state.value.prefs.lockedApps
        val checked = unique.map { viewModel.hiddenKey(it) in locked }.toBooleanArray()
        AppChecklist(activity, unique, checked.copyOf(), viewModel.appCatalog()::iconFor, LaunchableApp::label)
            .show(activity.getString(R.string.locked_apps)) { ticks ->
                val keys = unique.map(viewModel::hiddenKey)
                AppLock.setLocked(viewModel, keys.filterIndexed { i, _ -> ticks[i] }.toSet(), locked = true)
                AppLock.setLocked(viewModel, keys.filterIndexed { i, _ -> !ticks[i] }.toSet(), locked = false)
            }
    }

    private fun show(anchor: View) {
        host.closeOtherCards()
        val prefs = viewModel.state.value.prefs
        appsById = lockedApps()
        val adapter = newAdapter()
        val surface = Styles.resolve(activity, prefs).of(SurfaceId.FOLDER)
        var self: PopupWindow? = null
        var watch: Job? = null
        folderPopup.spacing = FolderSpacing.of(prefs)
        val shown = folderPopup.show(
            anchor = anchor,
            title = activity.getString(R.string.locked_apps),
            members = items(appsById),
            adapter = adapter,
            columnsOverride = prefs.folderColumns,
            mode = prefs.folderMode,
            scroll = prefs.folderScroll,
            surfaceColor = surface.surface,
            textColor = surface.text,
            cornerRadiiDp = surface.cornerRadiiDp,
            // The title row carries Edit, whatever the folder setting.
            showTitle = true,
            showCount = prefs.folderShowCount,
            shadow = prefs.folderShadow,
            glass = com.supernova.launcher.data.GlassPrefs.folder(prefs),
            blurPercent = com.supernova.launcher.data.GlassPrefs.folderBlur(prefs),
            animate = Animations.enabled(prefs),
            speed = Animations.factor(prefs),
            titleEditable = false,
            keepAboveScreenY = host.dockTopOnScreen(),
            actionLabel = activity.getString(R.string.edit),
            onAction = {
                self?.dismiss()
                pick()
            },
            onRename = {},
            onMenu = null,
            onDismiss = {
                watch?.cancel()
                host.onClosed(self)
                if (card === self) card = null
            }
        )
        self = shown
        card = shown
        host.onShown(shown, adapter)
        watch = keepCurrent(shown, adapter)
    }

    private fun newAdapter(): FolderMemberAdapter {
        val prefs = viewModel.state.value.prefs
        return FolderMemberAdapter(
            appCatalog = viewModel.appCatalog(),
            showLabels = prefs.folderLabels,
            labelPrefs = prefs,
            iconScale = if (prefs.folderMatchDesktop) prefs.iconScale else prefs.folderIconScale,
            onClick = { item ->
                appsById[item.id]?.let { app ->
                    if (viewModel.state.value.prefs.folderCloseOnLaunch) card?.dismiss()
                    host.launchApp(app)
                }
            },
            onLongPress = { view, item -> if (item.id in appsById) hold(view, item.id) }
        ).apply { decorateIcon = host::decorate }
    }

    // Held: take it out of the locked apps, back into the drawer.
    private fun hold(view: View, key: String) {
        host.showMenu(view) { menu ->
            menu.addRow(activity.getString(R.string.locked_apps_remove), R.drawable.ic_menu_show) {
                AppLock.setLocked(viewModel, setOf(key), locked = false)
            }
        }
    }

    // Kept to the locked apps while open; closes once none are left.
    private fun keepCurrent(shown: PopupWindow, adapter: FolderMemberAdapter): Job = activity.lifecycleScope.launch {
        viewModel.state.map { it.prefs.lockedApps to it.apps }.distinctUntilChanged().collect {
            val now = lockedApps()
            if (now.isEmpty()) {
                shown.dismiss()
                return@collect
            }
            if (now.keys.toList() != appsById.keys.toList()) {
                appsById = now
                adapter.submit(items(now))
            }
        }
    }

    // The locked apps installed now, by their key, in the drawer's order
    // and under the names the user gave them.
    private fun lockedApps(): Map<String, LaunchableApp> {
        val locked = viewModel.state.value.prefs.lockedApps
        if (locked.isEmpty()) return emptyMap()
        return viewModel.lockedAppsForCard().associateBy(viewModel::hiddenKey).filterKeys { it in locked }
    }

    private fun items(apps: Map<String, LaunchableApp>): List<LauncherItem> = apps.map { (id, app) ->
        LauncherItem(
            id = id,
            itemType = ItemType.APP,
            label = app.label,
            packageName = app.packageName,
            className = app.className,
            userSerial = app.userSerial
        )
    }
}
