package com.xposed.wetypehook

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.Process
import com.xposed.wetypehook.xposed.Log
import java.util.concurrent.atomic.AtomicBoolean

/**
 * 保存设置后一键重启微信输入法进程。
 *
 * 设置界面运行在宿主进程里，保存成功后向 com.tencent.wetype 发送广播；模块在每个宿主进程
 * （主进程与 :hld 键盘进程）都注册了接收器，各自收到后结束自身进程，系统在下次需要时
 * 重新拉起，新设置随之生效。
 */
internal object WeTypeProcessRestart {
    private const val HOST_PACKAGE = "com.tencent.wetype"
    private const val ACTION_RESTART = "com.xposed.wetypehook.action.RESTART_WETYPE"
    private const val EXTRA_TOKEN = "com.xposed.wetypehook.extra.RESTART_WETYPE_TOKEN"
    /** 防止其它应用随意结束输入法进程。 */
    private const val TOKEN = "wxkb-restart"

    private val registered = AtomicBoolean(false)

    /** 在宿主每个进程的模块初始化路径调用一次。 */
    @Suppress("UnspecifiedRegisterReceiverFlag")
    fun register(context: Context) {
        if (context.packageName != HOST_PACKAGE) return
        if (!registered.compareAndSet(false, true)) return
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                if (intent?.action != ACTION_RESTART) return
                if (intent.getStringExtra(EXTRA_TOKEN) != TOKEN) return
                Log.i("Restart WeType process on request")
                Process.killProcess(Process.myPid())
            }
        }
        val filter = IntentFilter(ACTION_RESTART)
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                // 同应用（同 UID，含跨进程）发送的广播仍可送达。
                context.registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED)
            } else {
                context.registerReceiver(receiver, filter)
            }
        }.onFailure {
            registered.set(false)
            Log.e("Failed:Register WeType restart receiver")
            Log.i(it)
        }
    }

    /** 由设置界面在保存成功后调用。 */
    fun requestRestart(context: Context) {
        runCatching {
            val intent = Intent(ACTION_RESTART)
                .setPackage(HOST_PACKAGE)
                .putExtra(EXTRA_TOKEN, TOKEN)
            context.sendBroadcast(intent)
        }.onFailure {
            Log.e("Failed:Request WeType process restart")
            Log.i(it)
        }
    }
}
