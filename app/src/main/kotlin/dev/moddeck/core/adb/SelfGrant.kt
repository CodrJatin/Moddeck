package dev.moddeck.core.adb

import android.content.Context
import android.os.Build
import android.provider.Settings
import android.util.Log
import androidx.core.content.edit
import dev.moddeck.core.adb.PairingLogic.GrantOutcome
import dev.moddeck.core.adb.PairingLogic.PairingError
import dev.moddeck.core.requirements.SecureSettingsPermission
import dev.moddeck.core.system.Network
import dev.moddeck.core.system.SecureSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Grants Moddeck WRITE_SECURE_SETTINGS without a computer: pairs with this phone's own
 * Wireless debugging, connects to its adbd over 127.0.0.1 and runs `pm grant`.
 *
 * The pairing code arrives through [PairingNotification], because the user has to keep the
 * pairing dialog in Settings open while typing it.
 */
object SelfGrant {
    private const val TAG = "SelfGrant"
    private const val PREFS = "self_grant"
    private const val KEY_TURN_OFF_AFTER = "turn_off_wireless_debugging_after"
    private const val FIND_TIMEOUT_MS = 10_000L
    /** Notification replies run in a broadcast receiver; stay well inside its time limit. */
    const val TOTAL_TIMEOUT_MS = 45_000L

    enum class Step(val label: String) {
        Pairing("Pairing with Wireless debugging…"),
        Connecting("Connecting…"),
        Granting("Granting the permission…"),
    }

    enum class Problem(val title: String, val detail: String, val askAgain: Boolean) {
        NoWifi("Connect to Wi-Fi first", "Wireless debugging only works on Wi-Fi.", false),
        BadCode("That isn't a 6-digit code", "Type the 6 digits shown under \"Wi-Fi pairing code\".", true),
        PairingNotFound(
            "Couldn't find the pairing code screen",
            "Keep \"Pair device with pairing code\" open in Wireless debugging, then type the code.",
            true,
        ),
        WrongCode("Wrong code", "Check the code in the pairing dialog and type it again.", true),
        ConnectNotFound(
            "Wireless debugging isn't on",
            "Paired, but Wireless debugging stopped. Turn it on and try again.",
            false,
        ),
        ConnectFailed("Couldn't connect to ADB", "Turn Wireless debugging off and on, then try again.", false),
        Xiaomi(
            "Xiaomi blocked the grant",
            "In Developer options, turn on \"USB debugging (Security settings)\", then try again.",
            false,
        ),
        GrantFailed("Android refused the grant", "Try the computer method below.", false),
        TimedOut("Took too long", "Try again with the pairing dialog open.", false),
    }

    sealed interface State {
        data object Idle : State
        data object WaitingForCode : State
        data class Working(val step: Step) : State
        data object Done : State
        data class Failed(val problem: Problem, val extra: String? = null) : State
    }

    private val _state = MutableStateFlow<State>(State.Idle)
    val state: StateFlow<State> = _state.asStateFlow()
    private val running = Mutex()
    /** The ADB connection in use, so the timeout can close it: blocked socket reads ignore interrupts. */
    @Volatile private var activeAdb: LocalAdb? = null

    fun isXiaomi() = PairingLogic.isXiaomi(Build.MANUFACTURER, Build.BRAND)

    fun isWirelessDebuggingOn(context: Context) =
        SecureSettings.getGlobalInt(context, SecureSettings.ADB_WIFI_ENABLED) == 1

    fun areDeveloperOptionsOn(context: Context) =
        SecureSettings.getGlobalInt(context, Settings.Global.DEVELOPMENT_SETTINGS_ENABLED) == 1

    /** Starts waiting for a code. Remembers whether Wireless debugging was off, to restore it. */
    fun start(context: Context) {
        if (Network.wifiIpv4(context) == null) {
            _state.value = State.Failed(Problem.NoWifi)
            return
        }
        val prefs = prefs(context)
        if (!prefs.contains(KEY_TURN_OFF_AFTER)) {
            prefs.edit { putBoolean(KEY_TURN_OFF_AFTER, !isWirelessDebuggingOn(context)) }
        }
        _state.value = State.WaitingForCode
        PairingNotification.askForCode(context)
    }

    fun cancel(context: Context) {
        PairingNotification.cancel(context)
        prefs(context).edit { remove(KEY_TURN_OFF_AFTER) }
        _state.value = State.Idle
    }

    /** Runs the whole grant with [rawCode]. Safe to call from a broadcast receiver's goAsync(). */
    suspend fun submitCode(context: Context, rawCode: CharSequence?) {
        if (!running.tryLock()) return
        try {
            val result = coroutineScope {
                // withTimeoutOrNull alone can't stop a read stuck on the socket; closing it can.
                val watchdog = launch {
                    delay(TOTAL_TIMEOUT_MS)
                    runCatching { activeAdb?.close() }
                }
                val outcome = withTimeoutOrNull(TOTAL_TIMEOUT_MS) { grant(context, rawCode) }
                    ?: State.Failed(Problem.TimedOut)
                watchdog.cancel()
                outcome
            }
            // What counts is whether Android now lists the permission, not how the talk with adbd ended.
            finish(context, if (SecureSettingsPermission.isMet(context)) State.Done else result)
        } finally {
            running.unlock()
        }
    }

    private fun finish(context: Context, result: State) {
        _state.value = result
        when (result) {
            State.Done -> {
                // The permission is ours now, so put Wireless debugging back the way it was.
                if (prefs(context).getBoolean(KEY_TURN_OFF_AFTER, false)) {
                    SecureSettings.putGlobalInt(context, SecureSettings.ADB_WIFI_ENABLED, 0)
                }
                prefs(context).edit { remove(KEY_TURN_OFF_AFTER) }
                PairingNotification.showDone(context)
            }
            is State.Failed ->
                if (result.problem.askAgain) PairingNotification.askForCode(context, result.problem)
                else PairingNotification.showFailed(context, result.problem)
            else -> Unit
        }
    }

    private suspend fun grant(context: Context, rawCode: CharSequence?): State {
        if (SecureSettingsPermission.isMet(context)) return State.Done
        val code = PairingLogic.normalizeCode(rawCode) ?: return State.Failed(Problem.BadCode)
        if (Network.wifiIpv4(context) == null) return State.Failed(Problem.NoWifi)

        progress(context, Step.Pairing)
        val pairingPort = AdbServices.findOwnPort(context, AdbServices.PAIRING, FIND_TIMEOUT_MS)
            ?: return State.Failed(Problem.PairingNotFound)

        val adb = runInterruptible(Dispatchers.IO) { LocalAdb(AdbKeys.generate()) }
        activeAdb = adb
        try {
            try {
                runInterruptible(Dispatchers.IO) { adb.pair(LocalAdb.HOST, pairingPort, code) }
            } catch (e: Exception) {
                Log.w(TAG, "Pairing failed", e)
                return when (PairingLogic.classifyPairingError(e)) {
                    PairingError.WrongCode -> State.Failed(Problem.WrongCode)
                    PairingError.ServiceGone -> State.Failed(Problem.PairingNotFound)
                    PairingError.Other -> State.Failed(Problem.ConnectFailed, e.message)
                }
            }

            progress(context, Step.Connecting)
            val connectPort = AdbServices.findOwnPort(context, AdbServices.CONNECT, FIND_TIMEOUT_MS)
                ?: return State.Failed(Problem.ConnectNotFound)
            val connected = try {
                runInterruptible(Dispatchers.IO) { adb.connect(LocalAdb.HOST, connectPort) }
            } catch (e: Exception) {
                Log.w(TAG, "Connecting failed", e)
                return State.Failed(Problem.ConnectFailed, e.message)
            }
            if (!connected) return State.Failed(Problem.ConnectFailed)

            progress(context, Step.Granting)
            val output = try {
                runInterruptible(Dispatchers.IO) {
                    adb.shell(PairingLogic.grantCommand(context.packageName), PairingLogic::isGrantOutputComplete)
                }
            } catch (e: Exception) {
                Log.w(TAG, "pm grant failed", e)
                return State.Failed(Problem.GrantFailed, e.message)
            }
            return when (val outcome = PairingLogic.parseGrantOutput(output, isXiaomi())) {
                GrantOutcome.Granted ->
                    if (SecureSettingsPermission.isMet(context)) State.Done
                    else State.Failed(Problem.GrantFailed, "The grant didn't stick.")
                GrantOutcome.NeedsXiaomiSecuritySetting -> State.Failed(Problem.Xiaomi)
                is GrantOutcome.Failed -> State.Failed(Problem.GrantFailed, outcome.message)
            }
        } finally {
            // Disconnects and destroys the in-memory key. Nothing was written to disk.
            activeAdb = null
            runCatching { adb.close() }
        }
    }

    private fun progress(context: Context, step: Step) {
        _state.value = State.Working(step)
        PairingNotification.showProgress(context, step)
    }

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}
