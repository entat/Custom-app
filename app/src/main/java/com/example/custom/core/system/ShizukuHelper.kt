package com.example.custom.core.system

import android.content.ComponentName
import android.content.Context
import android.content.ServiceConnection
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.IBinder
import android.os.Parcel
import androidx.core.content.pm.PackageInfoCompat
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import rikka.shizuku.Shizuku

enum class ShizukuStatus {
    DISCONNECTED,
    PERMISSION_REQUIRED,
    READY
}

data class ShellCommandResult(
    val exitCode: Int,
    val output: String
) {
    val isSuccess: Boolean get() = exitCode == 0
}

object ShizukuHelper {
    private const val REQUEST_CODE_SHIZUKU = 9001

    private val _status = MutableStateFlow(ShizukuStatus.DISCONNECTED)
    val status: StateFlow<ShizukuStatus> = _status.asStateFlow()

    private var initialized = false

    fun init() {
        if (initialized) return
        initialized = true
        Shizuku.addBinderReceivedListenerSticky { refreshStatus() }
        Shizuku.addBinderDeadListener { _status.value = ShizukuStatus.DISCONNECTED }
        Shizuku.addRequestPermissionResultListener { requestCode, grantResult ->
            if (requestCode == REQUEST_CODE_SHIZUKU) {
                refreshStatus()
            }
        }
        refreshStatus()
    }

    fun refreshStatus(): ShizukuStatus {
        val current = try {
            if (!Shizuku.pingBinder()) {
                ShizukuStatus.DISCONNECTED
            } else if (Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED) {
                ShizukuStatus.READY
            } else {
                ShizukuStatus.PERMISSION_REQUIRED
            }
        } catch (_: Throwable) {
            ShizukuStatus.DISCONNECTED
        }
        _status.value = current
        return current
    }

    fun requestPermission() {
        try {
            if (Shizuku.pingBinder() && Shizuku.checkSelfPermission() != PackageManager.PERMISSION_GRANTED) {
                Shizuku.requestPermission(REQUEST_CODE_SHIZUKU)
            }
        } catch (_: Throwable) {
        }
    }

    suspend fun runShellCommand(context: Context, command: String): ShellCommandResult? =
        withContext(Dispatchers.IO) {
            if (refreshStatus() != ShizukuStatus.READY) return@withContext null

            val binderDeferred = CompletableDeferred<IBinder?>()
            val isDebuggable = (context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0
            val pkgInfo = context.packageManager.getPackageInfo(context.packageName, 0)
            val versionCode = PackageInfoCompat.getLongVersionCode(pkgInfo).toInt()
            val args = Shizuku.UserServiceArgs(
                ComponentName(context.packageName, ShizukuShellService::class.java.name)
            )
                .daemon(false)
                .processNameSuffix("shizuku_shell")
                .debuggable(isDebuggable)
                .tag("custom_hub_shell")
                .version(versionCode)

            val connection = object : ServiceConnection {
                override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
                    if (!binderDeferred.isCompleted) binderDeferred.complete(service)
                }

                override fun onServiceDisconnected(name: ComponentName?) {
                    if (!binderDeferred.isCompleted) binderDeferred.complete(null)
                }
            }

            try {
                Shizuku.bindUserService(args, connection)
                val remote = withTimeoutOrNull(4_000L) { binderDeferred.await() }
                    ?: return@withContext null

                val data = Parcel.obtain()
                val reply = Parcel.obtain()
                try {
                    data.writeInterfaceToken(ShizukuShellService.DESCRIPTOR)
                    data.writeString(command)
                    remote.transact(ShizukuShellService.TRANSACTION_EXEC, data, reply, 0)
                    reply.readException()
                    val code = reply.readInt()
                    val output = reply.readString().orEmpty()
                    ShellCommandResult(code, output)
                } finally {
                    data.recycle()
                    reply.recycle()
                }
            } catch (_: Throwable) {
                null
            } finally {
                try {
                    Shizuku.unbindUserService(args, connection, true)
                } catch (_: Throwable) {
                }
            }
        }
}
