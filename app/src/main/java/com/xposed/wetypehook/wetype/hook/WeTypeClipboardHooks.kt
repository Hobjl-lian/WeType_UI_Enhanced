package com.xposed.wetypehook.wetype.hook

import com.xposed.wetypehook.wetype.settings.WeTypeSettings
import com.xposed.wetypehook.xposed.HookGate
import com.xposed.wetypehook.xposed.Log
import com.xposed.wetypehook.xposed.hookBefore
import org.luckypray.dexkit.DexKitBridge
import org.luckypray.dexkit.query.enums.StringMatchType
import java.lang.reflect.Field
import java.lang.reflect.Method
import java.lang.reflect.Modifier
import java.util.concurrent.atomic.AtomicBoolean

/**
 * WeType 剪贴板增强。
 *
 * 目标功能与宿主挂钩点（针对微信输入法 4.0.0 / wxkb_1382 离线核验）：
 * - 显示跨设备剪贴板：persist（剪贴板保存，fromScene==1 表示跨设备来源）
 *   改写为本地来源，以及 system_paste（commitTextPreferSystemPaste）末位开关改写；
 * - 解除复制字数限制：剪贴板文本长度上限 getter 返回极大值，超限提示方法跳过执行；
 * - 解除存留时间限制：把存留时间枚举 THREE_MONTHS 的 timeInMillis（90 天）
 *   改写为 100000 天。
 *
 * 宿主符号名会随版本混淆变化，因此全部按字符串常量与结构特征定位；
 * 任一目标定位失败只记录日志，不影响其它 hook 与模块功能。
 */
internal object WeTypeClipboardHooks {
    private const val PERSIST_ANCHOR = "saveClipboard fromScene:"
    private const val SYSTEM_PASTE_ANCHOR = "commitTextPreferSystemPaste itemId="
    private const val TEXT_LIMIT_ANCHOR = "clipboard_text_max_size_new"
    private const val EXCEED_TIP_ANCHOR = "renderClipboardContent show clipboard exceed size tip!!"
    private const val RETENTION_ANCHOR = "THREE_MONTHS"
    private const val TIME_IN_MILLIS_FIELD = "timeInMillis"

    /** 复制字数上限被放开后的返回值，与参考实现一致（1 亿）。 */
    private const val UNLIMITED_TEXT_LENGTH = 100_000_000

    /** 宿主默认存留时间：THREE_MONTHS = 90 天。 */
    private const val RETENTION_DEFAULT_MILLIS = 7_776_000_000L

    /** 解除限制后的存留时间：100000 天，等效无限。 */
    private const val RETENTION_UNLIMITED_MILLIS = 8_640_000_000_000L

    /** 跨设备来源标记，persist 时改写为 0（本地来源）。 */
    private const val CROSS_DEVICE_FROM_SCENE = 1

    private val installGuard = AtomicBoolean(false)

    @Volatile
    private var generation = 0

    @Volatile
    private var retentionTarget: RetentionTarget? = null

    private data class RetentionTarget(
        val instance: Any,
        val field: Field,
        var originalValue: Long?
    )

    /**
     * 在后台线程完成 dexkit 扫描与 hook 注册。热重载后再次调用时用 [generation]
     * 作废上一次未完成的安装。
     */
    fun install(hostApkPath: String, hostClassLoader: ClassLoader) {
        if (!installGuard.compareAndSet(false, true)) return
        val installGeneration = ++generation
        Thread({
            runCatching {
                System.loadLibrary("dexkit")
                DexKitBridge.create(hostApkPath).use { bridge ->
                    if (installGeneration != generation) return@use
                    installHooks(bridge, hostClassLoader, installGeneration)
                }
            }.onFailure {
                Log.e("Failed:Install WeType clipboard hooks")
                Log.i(it)
            }
        }, "WeTypeClipboardHooks").apply { isDaemon = true }.start()
    }

    /** 热重载前恢复对宿主状态的改写，并放弃正在进行的安装。 */
    fun prepareForHotReload() {
        generation++
        installGuard.set(false)
        val target = retentionTarget ?: return
        retentionTarget = null
        runCatching {
            synchronized(target) {
                if (target.field.getLong(target.instance) == RETENTION_UNLIMITED_MILLIS) {
                    target.originalValue?.let { target.field.setLong(target.instance, it) }
                }
            }
        }.onFailure {
            Log.i("Failed:Restore clipboard retention field before hot reload")
            Log.i(it)
        }
    }

    /**
     * 把存留时间开关的当前设置同步到宿主字段；键盘每次显示时调用一次。
     */
    fun syncRetentionSetting() {
        val target = retentionTarget ?: return
        runCatching {
            synchronized(target) {
                val current = target.field.getLong(target.instance)
                if (WeTypeSettings.isClipboardUnlimitedRetentionXposed()) {
                    if (target.originalValue == null && current != RETENTION_UNLIMITED_MILLIS) {
                        target.originalValue = current
                    }
                    if (current != RETENTION_UNLIMITED_MILLIS) {
                        target.field.setLong(target.instance, RETENTION_UNLIMITED_MILLIS)
                    }
                } else {
                    val original = target.originalValue
                    if (original != null) {
                        if (current == RETENTION_UNLIMITED_MILLIS) {
                            target.field.setLong(target.instance, original)
                        }
                        target.originalValue = null
                    }
                }
            }
        }.onFailure {
            Log.e("Failed:Sync clipboard retention field")
            Log.i(it)
        }
    }

    private fun installHooks(
        bridge: DexKitBridge,
        classLoader: ClassLoader,
        installGeneration: Int
    ) {
        val persistMethod = locatePersistMethod(bridge, classLoader)
        val systemPasteMethod = bridge.locateMethod(classLoader, SYSTEM_PASTE_ANCHOR)
            ?.takeIf { method -> method.parameterTypes.lastOrNull() == Boolean::class.javaPrimitiveType }
        val textLimitMethod = bridge.locateMethod(classLoader, TEXT_LIMIT_ANCHOR)
            ?.takeIf { method -> method.returnType == Int::class.javaPrimitiveType }
        val exceedTipMethod = bridge.locateMethod(classLoader, EXCEED_TIP_ANCHOR)
            ?.takeIf { method -> method.returnType == Void.TYPE }
        val retentionClass = bridge.locateClass(classLoader, RETENTION_ANCHOR)

        if (installGeneration != generation) return

        if (HookGate.enabled("wetype.clipboard.cross-device")) {
            hookCrossDevice(persistMethod, systemPasteMethod)
        }
        if (HookGate.enabled("wetype.clipboard.text-limit")) {
            hookTextLengthLimit(textLimitMethod, exceedTipMethod)
        }
        if (!HookGate.enabled("wetype.clipboard.retention")) {
            Log.i("Skip clipboard retention field")
            return
        }
        locateRetentionTarget(retentionClass)?.let { target ->
            retentionTarget = target
            syncRetentionSetting()
            Log.i("Success:Hook clipboard retention field")
        } ?: Log.i("Failed:Locate clipboard retention field")
    }

    /**
     * 剪贴板保存入口是 suspend 包装方法：字符串锚点在协程 lambda 类（Outer$lambda）里，
     * 需要跳回外层类并按 (candidate.*, long, int, Continuation) -> Object 签名定位。
     */
    private fun locatePersistMethod(bridge: DexKitBridge, classLoader: ClassLoader): Method? {
        val anchorClass = bridge.findMethod {
            matcher {
                usingStrings(listOf(PERSIST_ANCHOR), StringMatchType.Equals)
            }
        }.firstNotNullOfOrNull { data ->
            runCatching { data.getMethodInstance(classLoader).declaringClass }.getOrNull()
        } ?: return null
        val outerName = anchorClass.name.substringBeforeLast('$', missingDelimiterValue = "")
        if (outerName.isEmpty()) return null
        val outerClass = runCatching {
            Class.forName(outerName, false, classLoader)
        }.getOrNull() ?: return null
        return outerClass.declaredMethods.firstOrNull { method ->
            val parameterTypes = method.parameterTypes
            parameterTypes.size == 4 &&
                method.returnType == Any::class.java &&
                parameterTypes[0].name.contains(".candidate.") &&
                parameterTypes[1] == Long::class.javaPrimitiveType &&
                parameterTypes[2] == Int::class.javaPrimitiveType &&
                // 协程接口在混淆宿主里会变成 kotlin.coroutines.d（不含 Continuation 字样）。
                (parameterTypes[3].name.contains("Continuation") ||
                    parameterTypes[3].name.startsWith("kotlin.coroutines."))
        }
    }

    private fun DexKitBridge.locateMethod(classLoader: ClassLoader, anchor: String): Method? =
        runCatching {
            findMethod {
                matcher {
                    usingStrings(listOf(anchor), StringMatchType.Equals)
                }
            }.singleOrNull()?.getMethodInstance(classLoader)
        }.onFailure {
            Log.e("Failed:Locate clipboard method")
            Log.i(it)
        }.getOrNull()

    private fun DexKitBridge.locateClass(classLoader: ClassLoader, anchor: String): Class<*>? =
        runCatching {
            findClass {
                matcher {
                    usingEqStrings(anchor)
                }
            }.firstOrNull()?.name?.let { className ->
                Class.forName(className, true, classLoader)
            }
        }.onFailure {
            Log.e("Failed:Locate clipboard class")
            Log.i(it)
        }.getOrNull()

    private fun hookCrossDevice(persistMethod: Method?, systemPasteMethod: Method?) {
        persistMethod?.let { method ->
            runCatching {
                method.hookBefore { param ->
                    if (!WeTypeSettings.isClipboardCrossDeviceXposed()) return@hookBefore
                    val fromScene = param.argumentOrNull(2) as? Int ?: return@hookBefore
                    if (fromScene != CROSS_DEVICE_FROM_SCENE) return@hookBefore
                    // 跨设备来源按本地来源保存，剪贴板列表才会展示该内容。
                    param[2] = 0
                }
                Log.i("Success:Hook clipboard cross-device persist")
            }.onFailure {
                Log.e("Failed:Hook clipboard cross-device persist")
                Log.i(it)
            }
        } ?: Log.i("Failed:Locate clipboard cross-device persist method")

        systemPasteMethod?.let { method ->
            runCatching {
                method.hookBefore { param ->
                    if (!WeTypeSettings.isClipboardCrossDeviceXposed()) return@hookBefore
                    val lastIndex = param.argumentCount - 1
                    if (lastIndex < 0 || param[lastIndex] != true) return@hookBefore
                    param[lastIndex] = false
                }
                Log.i("Success:Hook clipboard cross-device system paste")
            }.onFailure {
                Log.e("Failed:Hook clipboard cross-device system paste")
                Log.i(it)
            }
        } ?: Log.i("Failed:Locate clipboard cross-device system paste method")
    }

    private fun hookTextLengthLimit(textLimitMethod: Method?, exceedTipMethod: Method?) {
        textLimitMethod?.let { method ->
            runCatching {
                method.hookBefore { param ->
                    if (!WeTypeSettings.isClipboardUnlimitedTextLengthXposed()) return@hookBefore
                    param.result = UNLIMITED_TEXT_LENGTH
                }
                Log.i("Success:Hook clipboard text length limit")
            }.onFailure {
                Log.e("Failed:Hook clipboard text length limit")
                Log.i(it)
            }
        } ?: Log.i("Failed:Locate clipboard text length limit method")

        exceedTipMethod?.let { method ->
            runCatching {
                method.hookBefore { param ->
                    if (!WeTypeSettings.isClipboardUnlimitedTextLengthXposed()) return@hookBefore
                    // void 方法直接返回即跳过原逻辑，不再弹出超限提示。
                    param.result = null
                }
                Log.i("Success:Hook clipboard exceed size tip")
            }.onFailure {
                Log.e("Failed:Hook clipboard exceed size tip")
                Log.i(it)
            }
        } ?: Log.i("Failed:Locate clipboard exceed size tip method")
    }

    /**
     * 在宿主存留时间枚举中定位“90 天”实例及其 timeInMillis 字段。
     */
    private fun locateRetentionTarget(retentionClass: Class<*>?): RetentionTarget? {
        retentionClass ?: return null
        for (field in retentionClass.declaredFields) {
            if (!Modifier.isStatic(field.modifiers)) continue
            val instance = runCatching {
                field.isAccessible = true
                field.get(null)
            }.getOrNull() ?: continue
            val timeField = findTimeInMillisField(instance.javaClass) ?: continue
            if (timeField.getLong(instance) != RETENTION_DEFAULT_MILLIS) continue
            return RetentionTarget(instance, timeField, null)
        }
        return null
    }

    private fun findTimeInMillisField(type: Class<*>): Field? {
        var current: Class<*>? = type
        while (current != null) {
            current.declaredFields.firstOrNull { field ->
                field.name == TIME_IN_MILLIS_FIELD &&
                    field.type == Long::class.javaPrimitiveType &&
                    !Modifier.isStatic(field.modifiers)
            }?.let { field ->
                field.isAccessible = true
                return field
            }
            current = current.superclass
        }
        return null
    }
}
