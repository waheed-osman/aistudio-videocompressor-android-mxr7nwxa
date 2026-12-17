package com.masar.organizer.core

import android.content.Context
import java.io.File
import java.security.MessageDigest

object AppLockManager {

    private const val PREFS_NAME = "masar_security_prefs"
    private const val KEY_PIN_HASH = "pin_hash"
    private const val KEY_LOCK_ON_LAUNCH = "lock_on_launch"
    private const val KEY_LOCK_ON_DELETE = "lock_on_delete"
    private const val SALT = "MasarVault::2026::"

    fun hashPin(pin: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val bytes = digest.digest((SALT + pin.trim()).toByteArray(Charsets.UTF_8))
        return bytes.joinToString("") { "%02x".format(it) }
    }

    fun hasPin(context: Context): Boolean {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return !prefs.getString(KEY_PIN_HASH, null).isNullOrEmpty()
    }

    fun setPin(context: Context, pin: String): Boolean {
        val clean = pin.trim()
        if (clean.length < 4) return false
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_PIN_HASH, hashPin(clean))
            .apply()
        return true
    }

    fun clearPin(context: Context) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .remove(KEY_PIN_HASH)
            .putBoolean(KEY_LOCK_ON_LAUNCH, false)
            .putBoolean(KEY_LOCK_ON_DELETE, false)
            .apply()
    }

    fun verifyPin(context: Context, pin: String): Boolean {
        val stored = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_PIN_HASH, null) ?: return false
        return stored == hashPin(pin)
    }

    fun isLockOnLaunch(context: Context): Boolean {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return hasPin(context) && prefs.getBoolean(KEY_LOCK_ON_LAUNCH, false)
    }

    fun setLockOnLaunch(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_LOCK_ON_LAUNCH, enabled)
            .apply()
    }

    fun isLockOnDelete(context: Context): Boolean {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return hasPin(context) && prefs.getBoolean(KEY_LOCK_ON_DELETE, false)
    }

    fun setLockOnDelete(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_LOCK_ON_DELETE, enabled)
            .apply()
    }

    fun getVaultDir(context: Context): File {
        val dir = File(context.filesDir, ".MasarVault")
        if (!dir.exists()) dir.mkdirs()
        val nomedia = File(dir, ".nomedia")
        if (!nomedia.exists()) runCatching { nomedia.createNewFile() }
        return dir
    }

    fun moveToVault(context: Context, sourcePath: String): File? {
        val src = File(sourcePath)
        if (!src.exists() || !src.isFile) return null
        val vaultDir = getVaultDir(context)
        var target = File(vaultDir, src.name)
        var idx = 1
        while (target.exists()) {
            val stem = src.nameWithoutExtension
            val ext = src.extension
            target = File(vaultDir, if (ext.isNotEmpty()) "${stem}_$idx.$ext" else "${stem}_$idx")
            idx++
        }
        return runCatching {
            if (src.renameTo(target)) target
            else {
                src.copyTo(target, overwrite = false)
                if (src.delete()) target else {
                    target.delete()
                    null
                }
            }
        }.getOrNull()
    }

    fun restoreFromVault(vaultFile: File, restoreDir: File): File? {
        if (!vaultFile.exists()) return null
        restoreDir.mkdirs()
        var target = File(restoreDir, vaultFile.name)
        var idx = 1
        while (target.exists()) {
            val stem = vaultFile.nameWithoutExtension
            val ext = vaultFile.extension
            target = File(restoreDir, if (ext.isNotEmpty()) "${stem}_$idx.$ext" else "${stem}_$idx")
            idx++
        }
        return runCatching {
            if (vaultFile.renameTo(target)) target
            else {
                vaultFile.copyTo(target, overwrite = false)
                if (vaultFile.delete()) target else null
            }
        }.getOrNull()
    }

    fun listVaultFiles(context: Context): List<File> {
        val dir = getVaultDir(context)
        return dir.listFiles()?.filter { it.isFile && it.name != ".nomedia" }?.sortedByDescending { it.lastModified() }
            ?: emptyList()
    }
}
