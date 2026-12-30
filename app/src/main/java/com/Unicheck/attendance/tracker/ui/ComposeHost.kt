@file:JvmName("ComposeHost")

package com.Unicheck.attendance.tracker.ui

import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import com.Unicheck.attendance.tracker.models.ClassModel
import com.Unicheck.attendance.tracker.ui.screens.DashboardScreen
import com.Unicheck.attendance.tracker.ui.screens.LoginComposeController
import com.Unicheck.attendance.tracker.ui.screens.LoginScreen
import com.Unicheck.attendance.tracker.ui.screens.MainComposeController
import com.Unicheck.attendance.tracker.ui.screens.SplashScreen
import com.Unicheck.attendance.tracker.ui.theme.UniCheckTheme
import java.util.function.BiConsumer
import java.util.function.Consumer

/**
 * Thin Java-callable bridge so existing Java Activities (SplashActivity.java
 * and further screens migrated per docs/MIGRATION_PLAN.md Phase 3) can host
 * a Compose screen with a single static call, without needing to be
 * rewritten as Kotlin themselves. Kotlin's `@Composable` lambda calling
 * convention doesn't map cleanly to a direct Java call site, so each screen
 * gets one small named function here instead of exposing `setContent`
 * directly to Java.
 *
 * Using `Runnable`, `Consumer`, and `BiConsumer` for Java callbacks ensures
 * seamless interop with Java method references (`this::method`) and lambdas
 * without requiring `return Unit.INSTANCE;` in Java.
 */
@JvmName("setSplashContent")
fun setSplashContent(activity: ComponentActivity) {
    activity.setContent {
        UniCheckTheme {
            SplashScreen()
        }
    }
}

/**
 * Hosts LoginScreen for LoginActivity.java (Phase 3a).
 */
@JvmName("setLoginContent")
fun setLoginContent(
    activity: ComponentActivity,
    controller: LoginComposeController,
    onSignIn: BiConsumer<String, String>,
    onForgotPassword: Runnable,
    onCreateAccount: Runnable,
) {
    activity.setContent {
        UniCheckTheme {
            LoginScreen(
                uiState = controller.state,
                onSignIn = { email, password -> onSignIn.accept(email, password) },
                onForgotPassword = { onForgotPassword.run() },
                onCreateAccount = { onCreateAccount.run() },
            )
        }
    }
}

/**
 * Hosts DashboardScreen inside an existing [composeView] (Phase 3b).
 */
@JvmName("setDashboardContent")
fun setDashboardContent(
    composeView: ComposeView,
    controller: MainComposeController,
    onRefresh: Runnable,
    onClassClick: Consumer<ClassModel>,
    onCreateClass: Runnable,
    onHistory: Runnable,
    onMyRoutine: Runnable,
    onUpload: Runnable,
) {
    composeView.setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
    composeView.setContent {
        UniCheckTheme {
            DashboardScreen(
                uiState = controller.state,
                onRefresh = { onRefresh.run() },
                onClassClick = { cls -> onClassClick.accept(cls) },
                onCreateClass = { onCreateClass.run() },
                onHistory = { onHistory.run() },
                onMyRoutine = { onMyRoutine.run() },
                onUpload = { onUpload.run() },
            )
        }
    }
}
