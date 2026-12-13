package io.github.alokdebnath.parlo.recorder.daemon

import android.annotation.SuppressLint
import android.content.Context
import android.os.Build
import android.telephony.TelephonyManager
import java.lang.reflect.InvocationHandler
import java.lang.reflect.InvocationTargetException
import java.lang.reflect.Proxy
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executor
import java.util.concurrent.TimeUnit
import java.util.function.Consumer

/**
 * Reads and changes the carrier's "forward when unanswered" setting (CFNRy) of the default voice
 * subscription.
 *
 * Why this lives in the daemon: the carrier's voicemail picks up an unanswered call after its own
 * timer, which can be sooner than Parlo's call assistant. Reading and writing the setting needs
 * `READ_PRIVILEGED_PHONE_STATE` and `MODIFY_PHONE_STATE`, which the shell user holds and Parlo
 * does not.
 *
 * `TelephonyManager.getCallForwarding`, `setCallForwarding` and `CallForwardingInfo` are system
 * APIs, absent from the public SDK, so they are called by reflection. They exist from Android 13;
 * earlier versions, and any failure, answer [ForwardingStatus.Unsupported] instead of crashing.
 */
@SuppressLint("PrivateApi", "SoonBlockedPrivateApi", "BlockedPrivateApi")
internal object CarrierForwarding {
    private const val CALLBACK_TIMEOUT_SECONDS = 8L
    private const val RESULT_SUCCESS = 0
    private const val TIMER_STEP_SECONDS = 5
    private const val FALLBACK_REASON_NO_REPLY = 2

    private val infoClass by lazy { Class.forName("android.telephony.CallForwardingInfo") }
    private val callbackClass by lazy {
        Class.forName("android.telephony.TelephonyManager\$CallForwardingInfoCallback")
    }

    private val noReply: Int by lazy {
        runCatching { infoClass.getField("REASON_NO_REPLY").getInt(null) }.getOrDefault(FALLBACK_REASON_NO_REPLY)
    }

    private val inline = Executor { it.run() }

    fun read(context: Context): ForwardingReply {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return unsupported("Needs Android 13 or later")
        return runCatching { query(telephony(context)) }.getOrElse {
            val reason = reasonOf(it)
            DaemonLog.warn("Could not read call forwarding: $reason")
            unsupported(reason)
        }
    }

    /** Sets the no-reply timer to [seconds] keeping the number, or switches it off when [seconds] is 0. */
    fun write(context: Context, seconds: Int): ForwardingWrite {
        val supported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
        if (!supported) return ForwardingWrite(false, "Needs Android 13 or later")
        val disabling = seconds == 0
        val validTimer = seconds in Protocol.MIN_NO_REPLY_SECONDS..Protocol.MAX_NO_REPLY_SECONDS &&
            seconds % TIMER_STEP_SECONDS == 0
        if (!disabling && !validTimer) {
            return ForwardingWrite(false, "The timer must be 5 to 30 seconds, in steps of 5")
        }
        return runCatching {
            val manager = telephony(context)
            val current = query(manager)
            if (current.status == ForwardingStatus.Active) {
                val timer = if (disabling) current.timerSeconds else seconds
                apply(manager, enabled = !disabling, current.number, timer)
            } else if (disabling && current.status == ForwardingStatus.NotActive) {
                // Already off is the goal of a disable.
                ForwardingWrite(true, "")
            } else {
                // A timer needs a number to forward to.
                ForwardingWrite(false, current.message.ifEmpty { "No-answer forwarding is not set up" })
            }
        }.getOrElse {
            val reason = reasonOf(it)
            DaemonLog.warn("Could not change call forwarding: $reason")
            ForwardingWrite(false, reason)
        }
    }

    /** Reflection wraps what the called method threw; the cause is the useful part. */
    private fun reasonOf(error: Throwable): String {
        val cause = (error as? InvocationTargetException)?.cause ?: error
        return cause.message ?: cause.toString()
    }

    private fun telephony(context: Context): TelephonyManager =
        context.getSystemService(TelephonyManager::class.java) ?: error("No telephony service")

    private fun query(manager: TelephonyManager): ForwardingReply {
        val latch = CountDownLatch(1)
        val answer = Answer<ForwardingReply>()
        val callback = Proxy.newProxyInstance(
            callbackClass.classLoader,
            arrayOf(callbackClass),
            InvocationHandler { proxy, method, args ->
                // Runs on a telephony binder thread: nothing may escape, and the latch always opens.
                try {
                    when (method.name) {
                        "onCallForwardingInfoAvailable" -> answer.value = describe(args[0])
                        "onError" -> answer.value = unsupported("The phone could not read it (error ${args[0]})")
                        "hashCode" -> return@InvocationHandler System.identityHashCode(proxy)
                        "equals" -> return@InvocationHandler proxy === args[0]
                        "toString" -> return@InvocationHandler "CarrierForwarding callback"
                    }
                } catch (e: Throwable) {
                    DaemonLog.warn("Could not read the forwarding answer: ${reasonOf(e)}")
                    answer.value = unsupported("The phone's answer could not be read")
                } finally {
                    if (method.declaringClass != Any::class.java) latch.countDown()
                }
                null
            },
        )
        TelephonyManager::class.java
            .getMethod("getCallForwarding", Int::class.javaPrimitiveType, Executor::class.java, callbackClass)
            .invoke(manager, noReply, inline, callback)
        val answered = latch.await(CALLBACK_TIMEOUT_SECONDS, TimeUnit.SECONDS)
        return answer.value.takeIf { answered } ?: unsupported("The phone did not answer")
    }

    private fun describe(info: Any?): ForwardingReply {
        val enabled = infoClass.getMethod("isEnabled").invoke(info) as Boolean
        if (!enabled) return ForwardingReply(ForwardingStatus.NotActive, "", 0, "")
        val number = infoClass.getMethod("getNumber").invoke(info) as String? ?: ""
        val timeout = infoClass.getMethod("getTimeoutSeconds").invoke(info) as Int
        return ForwardingReply(ForwardingStatus.Active, number, timeout, "")
    }

    /** A value written on a binder thread and read by the waiting caller. */
    private class Answer<T> {
        @Volatile var value: T? = null
    }

    private fun apply(manager: TelephonyManager, enabled: Boolean, number: String, seconds: Int): ForwardingWrite {
        val info = infoClass.getConstructor(
            Boolean::class.javaPrimitiveType,
            Int::class.javaPrimitiveType,
            String::class.java,
            Int::class.javaPrimitiveType,
        ).newInstance(enabled, noReply, number, seconds)
        val latch = CountDownLatch(1)
        val answer = Answer<Int>()
        val listener = Consumer<Int> {
            answer.value = it
            latch.countDown()
        }
        TelephonyManager::class.java
            .getMethod("setCallForwarding", infoClass, Executor::class.java, Consumer::class.java)
            .invoke(manager, info, inline, listener)
        val answered = latch.await(CALLBACK_TIMEOUT_SECONDS, TimeUnit.SECONDS)
        val code = answer.value
        return when {
            !answered || code == null -> ForwardingWrite(false, "The phone did not answer")
            code == RESULT_SUCCESS -> ForwardingWrite(true, "")
            else -> ForwardingWrite(false, "The carrier refused it (code $code)")
        }
    }

    private fun unsupported(message: String) = ForwardingReply(ForwardingStatus.Unsupported, "", 0, message)
}
