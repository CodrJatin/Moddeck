package dev.toolkit.core

import android.content.Context
import androidx.compose.runtime.Composable

/**
 * A one-time setup step that one or more features depend on, such as a permission.
 * The home screen gathers the unmet requirements of all enabled features and shows
 * each one once, with its [SetupContent].
 */
abstract class Requirement {
    abstract val id: String
    abstract val title: String
    abstract fun isMet(context: Context): Boolean

    /**
     * Instructions and actions that let the user satisfy this requirement.
     * Call [onChanged] after an action that may have met it, so the screen re-checks.
     */
    @Composable
    abstract fun SetupContent(onChanged: () -> Unit)
}
