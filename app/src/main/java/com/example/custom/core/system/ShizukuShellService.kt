package com.example.custom.core.system

import android.os.Binder
import android.os.Parcel
import androidx.annotation.Keep
import java.io.BufferedReader
import java.io.InputStreamReader
import kotlin.system.exitProcess

/**
 * Runs inside the Shizuku privileged process (UID 2000 / shell or UID 0 / root)
 * to execute system toggle commands such as Wi-Fi, Bluetooth, Location, and Battery Saver.
 */
@Keep
class ShizukuShellService : Binder() {

    override fun onTransact(code: Int, data: Parcel, reply: Parcel?, flags: Int): Boolean {
        when (code) {
            TRANSACTION_DESTROY -> {
                exitProcess(0)
            }
            TRANSACTION_EXEC -> {
                data.enforceInterface(DESCRIPTOR)
                val command = data.readString().orEmpty()
                val result = executeCommand(command)
                reply?.writeNoException()
                reply?.writeInt(result.first)
                reply?.writeString(result.second)
                return true
            }
        }
        return super.onTransact(code, data, reply, flags)
    }

    private fun executeCommand(command: String): Pair<Int, String> {
        return try {
            val process = Runtime.getRuntime().exec(arrayOf("sh", "-c", command))
            val output = StringBuilder()
            BufferedReader(InputStreamReader(process.inputStream)).use { reader ->
                reader.lineSequence().forEach { output.appendLine(it) }
            }
            BufferedReader(InputStreamReader(process.errorStream)).use { reader ->
                reader.lineSequence().forEach { output.appendLine(it) }
            }
            val exitCode = process.waitFor()
            exitCode to output.toString().trim()
        } catch (t: Throwable) {
            -1 to (t.message ?: "Unknown error")
        }
    }

    companion object {
        const val DESCRIPTOR = "com.example.custom.core.system.IShizukuShellService"
        const val TRANSACTION_EXEC = FIRST_CALL_TRANSACTION + 1
        // Shizuku's built-in destroy transaction code (see rikka.shizuku.Shizuku)
        const val TRANSACTION_DESTROY = 16777115
    }
}
