package com.chintu.embroidery.data.update

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.os.Build
import java.io.File

class UpdateInstallReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != AppUpdater.ACTION_INSTALL_STATUS) return
        val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, -1)
        val statusMsg = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE)

        when (status) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                val confirmIntent = getParcelableIntent(intent, Intent.EXTRA_INTENT)
                if (confirmIntent != null) {
                    confirmIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    runCatching {
                        context.startActivity(confirmIntent)
                        AppUpdater.emitInstallEvent(UpdateInstallEvent.PendingUserAction)
                    }.onFailure { err ->
                        clearRelaunchFlag(context)
                        AppUpdater.emitInstallEvent(
                            UpdateInstallEvent.Failure("Could not open installer: ${err.message}")
                        )
                    }
                } else {
                    clearRelaunchFlag(context)
                    AppUpdater.emitInstallEvent(
                        UpdateInstallEvent.Failure("Installer confirmation missing.")
                    )
                }
            }

            PackageInstaller.STATUS_SUCCESS -> {
                AppUpdater.emitInstallEvent(UpdateInstallEvent.Success)
            }

            else -> {
                clearRelaunchFlag(context)
                val msg = when (status) {
                    PackageInstaller.STATUS_FAILURE_ABORTED -> "Update cancelled."
                    PackageInstaller.STATUS_FAILURE_CONFLICT ->
                        "App signature or package conflicts with existing installation."
                    PackageInstaller.STATUS_FAILURE_INCOMPATIBLE ->
                        "Update APK is not compatible with this device."
                    PackageInstaller.STATUS_FAILURE_INVALID ->
                        "Downloaded APK package is invalid."
                    PackageInstaller.STATUS_FAILURE_STORAGE ->
                        "Not enough storage space to install update."
                    else -> statusMsg?.takeIf { it.isNotBlank() } ?: "Installation failed (code $status)."
                }
                AppUpdater.emitInstallEvent(UpdateInstallEvent.Failure(msg))
            }
        }
    }

    private fun clearRelaunchFlag(context: Context) {
        context.getSharedPreferences(AppUpdater.PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(AppUpdater.KEY_PENDING_RELAUNCH, false)
            .apply()
    }

    @Suppress("DEPRECATION")
    private fun getParcelableIntent(source: Intent, key: String): Intent? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            source.getParcelableExtra(key, Intent::class.java)
        } else {
            source.getParcelableExtra(key)
        }
    }
}

class AppUpdatedReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_MY_PACKAGE_REPLACED) return

        val updatesDir = File(context.cacheDir, AppUpdater.UPDATES_DIR)
        if (updatesDir.exists()) {
            updatesDir.deleteRecursively()
        }

        val prefs = context.getSharedPreferences(AppUpdater.PREFS_NAME, Context.MODE_PRIVATE)
        val shouldRelaunch = prefs.getBoolean(AppUpdater.KEY_PENDING_RELAUNCH, false)
        if (!shouldRelaunch) return

        prefs.edit().putBoolean(AppUpdater.KEY_PENDING_RELAUNCH, false).apply()

        val launchIntent = context.packageManager.getLaunchIntentForPackage(context.packageName)
            ?.apply {
                addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_CLEAR_TOP or
                        Intent.FLAG_ACTIVITY_SINGLE_TOP
                )
            } ?: return

        runCatching {
            context.startActivity(launchIntent)
        }
    }
}
