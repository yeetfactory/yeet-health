package top.yeetfactory.health

import android.Manifest
import android.app.UiModeManager
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.health.connect.HealthConnectManager
import android.health.connect.HealthPermissions
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts.CreateDocument
import androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions
import androidx.activity.result.contract.ActivityResultContracts.RequestPermission
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.net.toUri
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import top.yeetfactory.health.core.DeviceKind
import top.yeetfactory.health.core.Format
import top.yeetfactory.health.core.Health
import top.yeetfactory.health.core.ThemeMode
import top.yeetfactory.health.core.WorkoutKind
import top.yeetfactory.health.data.Access
import top.yeetfactory.health.data.Export
import top.yeetfactory.health.data.HealthConnect
import top.yeetfactory.health.live.HeartLink
import top.yeetfactory.health.notify.SyncWorker
import top.yeetfactory.health.ui.AccessStep
import top.yeetfactory.health.ui.DeviceStep
import top.yeetfactory.health.ui.GoogleHealthStep
import top.yeetfactory.health.ui.HealthTheme
import top.yeetfactory.health.ui.LiveStep
import top.yeetfactory.health.ui.Main
import top.yeetfactory.health.ui.NoticesStep
import top.yeetfactory.health.ui.ReadingStep
import top.yeetfactory.health.ui.SetupStep
import top.yeetfactory.health.ui.WelcomeScreen
import top.yeetfactory.health.ui.WhyScreen
import top.yeetfactory.health.ui.rememberUse24h
import top.yeetfactory.health.ui.stepsFor
import top.yeetfactory.health.widget.Widgets
import java.time.LocalDate

class MainActivity : ComponentActivity() {
    /** A screen a notification or widget asked for, until it has been opened. */
    private val asked = MutableStateFlow<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(navigationBarStyle = SystemBarStyle.auto(0, 0))
        super.onCreate(savedInstanceState)
        val app = application as HealthApp
        applyTheme(app.store.value.theme)
        if (savedInstanceState == null) asked.value = screenIn(intent)
        setContent {
            HealthTheme {
                val want by asked.collectAsStateWithLifecycle()
                App(app, want) { asked.value = null }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        asked.value = screenIn(intent)
    }

    private fun screenIn(intent: Intent): String? =
        if (intent.action ==
            Intent.ACTION_VIEW_PERMISSION_USAGE
        ) {
            "why"
        } else {
            intent.getStringExtra(SCREEN)
        }

    companion object {
        private const val SCREEN = "screen"

        fun intent(
            context: Context,
            screen: String,
        ): Intent =
            Intent(
                context,
                MainActivity::class.java,
            ).putExtra(SCREEN, screen).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
    }
}

/** Android remembers this for the app, so even the splash screen opens in the right colours. */
private fun Context.applyTheme(mode: ThemeMode) =
    getSystemService(UiModeManager::class.java).setApplicationNightMode(
        when (mode) {
            ThemeMode.SYSTEM -> UiModeManager.MODE_NIGHT_AUTO
            ThemeMode.LIGHT -> UiModeManager.MODE_NIGHT_NO
            ThemeMode.DARK -> UiModeManager.MODE_NIGHT_YES
        },
    )

private fun Context.open(vararg intents: Intent) {
    for (intent in intents) {
        try {
            startActivity(intent)
            return
        } catch (_: ActivityNotFoundException) {
            continue
        }
    }
    Toast.makeText(this, "Nothing on this phone can open that", Toast.LENGTH_SHORT).show()
}

private fun Context.openGoogleHealth() {
    val app = packageManager.getLaunchIntentForPackage(HealthConnect.GOOGLE_HEALTH)
    val store = Intent(Intent.ACTION_VIEW, "market://details?id=${HealthConnect.GOOGLE_HEALTH}".toUri())
    if (app != null) open(app) else open(store)
}

private fun Context.openHealthConnect() =
    open(
        Intent(HealthConnectManager.ACTION_MANAGE_HEALTH_PERMISSIONS).putExtra(Intent.EXTRA_PACKAGE_NAME, packageName),
        Intent("android.health.connect.action.HEALTH_HOME_SETTINGS"),
    )

@Composable
private fun App(
    app: HealthApp,
    want: String?,
    onOpen: () -> Unit,
) {
    val context = LocalContext.current
    val settings by app.store.settings.collectAsStateWithLifecycle()
    val health by app.repository.health.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { if (settings.onboarded) app.refresh() }
    if (want == "why" && !settings.onboarded) {
        BackHandler(onBack = onOpen)
        WhyScreen(onOpen)
        return
    }
    if (!settings.onboarded) {
        Setup(app, health) {
            app.store.change { it.copy(onboarded = true) }
            context.applicationContext.let(SyncWorker::schedule)
        }
        return
    }
    val now = health ?: return
    val scope = rememberCoroutineScope()
    val sync by app.repository.sync.collectAsStateWithLifecycle()
    val live by app.live.state.collectAsStateWithLifecycle()
    val use24 = rememberUse24h()
    val format = remember(use24, settings.miles) { Format(use24, settings.miles) }
    val access = rememberAccess(app)
    val export =
        rememberLauncherForActivityResult(CreateDocument("application/json")) { uri ->
            if (uri != null) {
                scope.launch {
                    val saved =
                        withContext(Dispatchers.IO) {
                            runCatching {
                                context.contentResolver
                                    .openOutputStream(
                                        uri,
                                        "wt",
                                    )!!
                                    .use { it.write(Export.json(now).toByteArray()) }
                            }.isSuccess
                        }
                    Toast.makeText(context, if (saved) "Copy saved" else "The copy couldn't be saved there", Toast.LENGTH_SHORT).show()
                }
            }
        }
    Main(
        app = app,
        health = now,
        sync = sync,
        live = live,
        format = format,
        want = want,
        onArrive = onOpen,
        onTheme = { mode ->
            app.store.change { it.copy(theme = mode) }
            context.applyTheme(mode)
        },
        onAccess = access,
        onGoogleHealth = { context.openGoogleHealth() },
        onExport = { export.launch("yeet-health-${LocalDate.now()}.json") },
        onDelete = { scope.launch { app.deleteEverything() } },
        onAddWidget = { kind, style ->
            if (!Widgets.add(
                    context,
                    kind,
                    style,
                    now,
                )
            ) {
                Toast.makeText(context, "Hold an empty spot on your home screen to add it", Toast.LENGTH_LONG).show()
            }
        },
    )
}

/**
 * Asks Android for Health Connect access. When Android no longer shows its question, because it was turned down twice,
 * Health Connect's own page for this app opens instead.
 */
@Composable
private fun rememberAccess(app: HealthApp): () -> Unit {
    val context = LocalContext.current
    var started by remember { mutableLongStateOf(0L) }
    val ask =
        rememberLauncherForActivityResult(RequestMultiplePermissions()) { answers ->
            if (answers.values.none { it } && System.currentTimeMillis() - started < INSTANT) context.openHealthConnect()
            app.refresh()
        }
    return {
        val missing = permissions(Access.entries.toSet()).filterNot(app.connect::has)
        started = System.currentTimeMillis()
        if (missing.isEmpty()) context.openHealthConnect() else ask.launch(missing.toTypedArray())
    }
}

private const val INSTANT = 700L

private fun permissions(chosen: Set<Access>): List<String> =
    chosen.flatMap { it.permissions } + HealthPermissions.READ_HEALTH_DATA_HISTORY + HealthPermissions.READ_HEALTH_DATA_IN_BACKGROUND

@Composable
private fun Setup(
    app: HealthApp,
    health: Health?,
    onDone: () -> Unit,
) {
    val context = LocalContext.current
    val settings by app.store.settings.collectAsStateWithLifecycle()
    val sync by app.repository.sync.collectAsStateWithLifecycle()
    var step by rememberSaveable { mutableStateOf(SetupStep.WELCOME) }
    var chosen by rememberSaveable { mutableStateOf(Access.entries.toList()) }
    val steps = stepsFor(settings.device)

    fun next() {
        step = steps[minOf(steps.lastIndex, steps.indexOf(step) + 1)]
    }

    fun back() {
        step = steps[maxOf(0, steps.indexOf(step) - 1)]
    }
    BackHandler(step != SetupStep.WELCOME) { back() }
    val health4 =
        rememberLauncherForActivityResult(RequestMultiplePermissions()) {
            app.refresh()
            next()
        }
    val notices = rememberLauncherForActivityResult(RequestPermission()) { next() }
    val bluetooth = rememberLauncherForActivityResult(RequestMultiplePermissions()) { next() }
    when (step) {
        SetupStep.WELCOME -> {
            WelcomeScreen(::next)
        }

        SetupStep.DEVICE -> {
            DeviceStep(settings.device, { kind -> app.store.change { it.copy(device = kind) } }, ::back, ::next)
        }

        SetupStep.GOOGLE_HEALTH -> {
            val installed = context.packageManager.getLaunchIntentForPackage(HealthConnect.GOOGLE_HEALTH) != null
            GoogleHealthStep(settings.device, installed, { context.openGoogleHealth() }, ::back, ::next)
        }

        SetupStep.ACCESS -> {
            AccessStep(settings.device, chosen.toSet(), {
                chosen = it.toList()
            }, ::back, { health4.launch(permissions(chosen.toSet()).toTypedArray()) }, ::next)
        }

        SetupStep.NOTICES -> {
            NoticesStep(
                kind = settings.device,
                chosen = settings.notices,
                onChange = { on -> app.store.change { it.copy(notices = on) } },
                onBack = ::back,
                onAsk = { notices.launch(Manifest.permission.POST_NOTIFICATIONS) },
                onSkip = ::next,
            )
        }

        SetupStep.LIVE -> {
            LiveStep(settings.device, ::back, { bluetooth.launch(HeartLink.permissions) }, ::next)
        }

        SetupStep.READING -> {
            LaunchedEffect(Unit) { if (!sync.running && health?.isEmpty != false) app.refresh() }
            ReadingStep(settings.device, health, sync, ::back, onDone)
        }
    }
}

val DeviceKind.hasHeart: Boolean get() = this != DeviceKind.PHONE
