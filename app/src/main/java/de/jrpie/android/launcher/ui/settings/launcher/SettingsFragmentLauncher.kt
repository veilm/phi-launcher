package de.jrpie.android.launcher.ui.settings.launcher

import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.os.Build
import android.os.Bundle
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.preference.Preference
import androidx.preference.PreferenceFragmentCompat
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import de.jrpie.android.launcher.Application
import de.jrpie.android.launcher.R
import de.jrpie.android.launcher.actions.lock.LockMethod
import de.jrpie.android.launcher.actions.openAppsList
import de.jrpie.android.launcher.backup.exportSettings
import de.jrpie.android.launcher.backup.importSettings
import de.jrpie.android.launcher.icons.CustomIconPackHandle
import de.jrpie.android.launcher.icons.IconPack
import de.jrpie.android.launcher.icons.IconPackHandle
import de.jrpie.android.launcher.icons.loadIconPacks
import de.jrpie.android.launcher.limits.showBlockList
import de.jrpie.android.launcher.preferences.LauncherPreferences
import de.jrpie.android.launcher.preferences.theme.ColorTheme
import de.jrpie.android.launcher.setDefaultHomeScreen
import kotlin.system.exitProcess


/**
 * The [SettingsFragmentLauncher] is a used as a tab in the SettingsActivity.
 *
 * It is used to change themes, select wallpapers ... theme related stuff
 */
class SettingsFragmentLauncher : PreferenceFragmentCompat() {

    // TODO: move
    inner class IconPackRecyclerAdapter(
        val context: Context,
        val onClick: (IconPackHandle) -> Unit
    ) :
        RecyclerView.Adapter<IconPackRecyclerAdapter.ViewHolder>() {
        private val iconPackHandles = loadIconPacks(context)

        inner class ViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
            val label: TextView = itemView.findViewById(R.id.dialog_select_icon_pack_row_label)
            val packageName: TextView =
                itemView.findViewById(R.id.dialog_select_icon_pack_row_package_name)
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
            val inflater = LayoutInflater.from(parent.context)
            val view: View = inflater.inflate(R.layout.dialog_select_icon_pack_row, parent, false)
            return ViewHolder(view)
        }

        override fun onBindViewHolder(holder: ViewHolder, position: Int) {
            val iconPack = iconPackHandles[position]
            holder.label.text = iconPack.getLabel(context)
            holder.packageName.text = (iconPack as? CustomIconPackHandle)?.packageName ?: ""
            holder.itemView.setOnClickListener {
                onClick(iconPack)
            }
        }

        override fun getItemCount(): Int {
            return iconPackHandles.size
        }
    }


    private val exportFile =
        registerForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
            uri ?: return@registerForActivityResult
            val message = try {
                requireContext().contentResolver.openOutputStream(uri, "wt")!!
                    .use { it.write(exportSettings().toByteArray()) }
                R.string.settings_exported
            } catch (e: Exception) {
                Log.w("Launcher", "Couldn't export the settings", e)
                R.string.settings_export_failed
            }
            Toast.makeText(requireContext(), message, Toast.LENGTH_LONG).show()
        }

    private val importFile =
        registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            uri ?: return@registerForActivityResult
            try {
                importSettings(
                    requireContext().contentResolver.openInputStream(uri)!!
                        .use { it.readBytes().decodeToString() }
                )
            } catch (e: Exception) {
                Log.w("Launcher", "Couldn't import the settings", e)
                Toast.makeText(requireContext(), R.string.settings_import_failed, Toast.LENGTH_LONG)
                    .show()
                return@registerForActivityResult
            }
            // Android starts the home app again
            exitProcess(0)
        }

    private var sharedPreferencesListener =
        SharedPreferences.OnSharedPreferenceChangeListener { _, prefKey ->
            if (prefKey?.startsWith("clock.") == true) {
                updateVisibility()
            }
        }

    private fun updateVisibility() {
        val showSeconds = findPreference<androidx.preference.Preference>(
            LauncherPreferences.clock().keys().showSeconds()
        )
        val timeVisible = LauncherPreferences.clock().timeVisible()
        showSeconds?.isVisible = timeVisible

        val background = findPreference<androidx.preference.Preference>(
            LauncherPreferences.theme().keys().background()
        )
        val lightTheme = LauncherPreferences.theme().colorTheme() == ColorTheme.LIGHT
        background?.isVisible = !lightTheme

        val iconPack = findPreference<androidx.preference.Preference>(
            LauncherPreferences.theme().keys().iconPack()
        )
        iconPack?.summary =
            IconPack.getSelectedIconPack(requireContext()).getLabel(requireContext())

        val monochromeIcons = findPreference<androidx.preference.Preference>(
            LauncherPreferences.theme().keys().monochromeIcons()
        )
        monochromeIcons?.isVisible = !LauncherPreferences.theme().colorTheme().forceMonochrome

        val hidePausedApps = findPreference<androidx.preference.Preference>(
            LauncherPreferences.apps().keys().hidePausedApps()
        )
        hidePausedApps?.isVisible = Build.VERSION.SDK_INT >= Build.VERSION_CODES.N
    }

    override fun onStart() {
        super.onStart()
        LauncherPreferences.getSharedPreferences()
            .registerOnSharedPreferenceChangeListener(sharedPreferencesListener)
    }

    override fun onPause() {
        LauncherPreferences.getSharedPreferences()
            .unregisterOnSharedPreferenceChangeListener(sharedPreferencesListener)
        super.onPause()
    }

    override fun onCreatePreferences(savedInstanceState: Bundle?, rootKey: String?) {
        setPreferencesFromResource(R.xml.preferences, rootKey)

        val selectWallpaper = findPreference<androidx.preference.Preference>(
            LauncherPreferences.theme().keys().wallpaper()
        )
        selectWallpaper?.setOnPreferenceClickListener {
            // https://github.com/LineageOS/android_packages_apps_Trebuchet/blob/6caab89b21b2b91f0a439e1fd8c4510dcb255819/src/com/android/launcher3/views/OptionsPopupView.java#L271
            val intent = Intent(Intent.ACTION_SET_WALLPAPER)
                .putExtra("com.android.wallpaper.LAUNCH_SOURCE", "app_launched_launcher")
                .putExtra("com.android.launcher3.WALLPAPER_FLAVOR", "focus_wallpaper")
            startActivity(intent)
            true
        }
        val chooseHomeScreen = findPreference<androidx.preference.Preference>(
            LauncherPreferences.general().keys().chooseHomeScreen()
        )
        chooseHomeScreen?.setOnPreferenceClickListener {
            setDefaultHomeScreen(requireContext(), checkDefault = false)
            true
        }
        var iconPack = findPreference<androidx.preference.Preference>(
            LauncherPreferences.theme().keys().iconPack()
        )
        iconPack?.onPreferenceClickListener = Preference.OnPreferenceClickListener {
            AlertDialog.Builder(requireContext(), R.style.AlertDialogCustom)
                .setTitle(getString(R.string.dialog_select_icon_pack_title))
                .setView(R.layout.dialog_select_icon_pack)
                .setNegativeButton(android.R.string.cancel, null)
                .create().also { it.show() }.let { dialog ->
                    val viewManager = LinearLayoutManager(dialog.context)
                    val viewAdapter = IconPackRecyclerAdapter(dialog.context) { handle ->
                        LauncherPreferences.theme().iconPack(handle)
                        (context?.applicationContext as? Application)?.loadApps()
                        dialog.dismiss()
                    }
                    dialog.findViewById<RecyclerView>(R.id.dialog_select_icon_pack_recycler).apply {
                        setHasFixedSize(true)
                        layoutManager = viewManager
                        adapter = viewAdapter
                    }
                }
            true
        }


        val hiddenApps = findPreference<androidx.preference.Preference>(
            LauncherPreferences.apps().keys().hidden()
        )
        hiddenApps?.setOnPreferenceClickListener {
            openAppsList(requireContext(), hidden = true)
            true
        }

        findPreference<Preference>(getString(R.string.settings_blocked_apps_key))
            ?.setOnPreferenceClickListener {
                showBlockList(requireContext())
                true
            }
        findPreference<Preference>(getString(R.string.settings_export_key))
            ?.setOnPreferenceClickListener {
                exportFile.launch("launcher-settings.json")
                true
            }
        findPreference<Preference>(getString(R.string.settings_import_key))
            ?.setOnPreferenceClickListener {
                importFile.launch(arrayOf("*/*"))
                true
            }

        val lockMethod = findPreference<androidx.preference.Preference>(
            LauncherPreferences.actions().keys().lockMethod()
        )

        lockMethod?.setOnPreferenceClickListener {
            LockMethod.chooseMethod(requireContext())
            true
        }

        findPreference<androidx.preference.DropDownPreference>(
            LauncherPreferences.theme().keys().colorTheme()
        )?.apply {
            entries = ColorTheme.entries.filter { x -> x.isAvailable() }
                .map { x -> x.getLabel(requireContext()) }.toTypedArray()
            entryValues = ColorTheme.entries.filter { x -> x.isAvailable() }
                .map { x -> x.name }.toTypedArray()
        }


        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) {
            lockMethod?.isVisible = false
        }

        updateVisibility()
    }
}
