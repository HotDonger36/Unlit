package com.unlit.app.data

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import androidx.compose.ui.graphics.Color
import com.unlit.app.R

/** The launcher icons you can pick in Settings. Each is an activity-alias in the manifest. */
enum class AppIcon(val alias: String, val label: String, val rim: Color, val res: Int) {
    PURPLE("IconPurple", "Purple", Color(0xFFA98BFF), R.drawable.ic_launcher_foreground),
    WHITE("IconWhite", "White", Color(0xFFEDEDED), R.drawable.ic_launcher_foreground_white),
    AMBER("IconAmber", "Amber", Color(0xFFF2B84B), R.drawable.ic_launcher_foreground_amber),
    RED("IconRed", "Red", Color(0xFFFF5A5F), R.drawable.ic_launcher_foreground_red);

    companion object {
        fun current(context: Context): AppIcon {
            val pm = context.packageManager
            // Purple is on by default in the manifest; any other is on only once picked.
            return entries.firstOrNull { it != PURPLE && pm.getComponentEnabledSetting(component(context, it)) == PackageManager.COMPONENT_ENABLED_STATE_ENABLED }
                ?: PURPLE
        }

        /** Turns the chosen icon on and the others off. The launcher can take a few seconds to update. */
        fun set(context: Context, icon: AppIcon) {
            val pm = context.packageManager
            pm.setComponentEnabledSetting(component(context, icon), PackageManager.COMPONENT_ENABLED_STATE_ENABLED, PackageManager.DONT_KILL_APP)
            for (other in entries) if (other != icon) {
                pm.setComponentEnabledSetting(component(context, other), PackageManager.COMPONENT_ENABLED_STATE_DISABLED, PackageManager.DONT_KILL_APP)
            }
        }

        private fun component(context: Context, icon: AppIcon) =
            ComponentName(context.packageName, "com.unlit.app.${icon.alias}")
    }
}
