package com.huanchengfly.tieba.post.ui.page

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Stable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.navigation.NavHostController
import com.huanchengfly.tieba.post.ui.page.destinations.AppDestination

@Stable
interface AppNavigator {
    fun navigate(direction: AppDestination)
    fun navigateUp(): Boolean
}

@Stable
class NavControllerAppNavigator(
    private val navController: NavHostController,
) : AppNavigator {
    override fun navigate(direction: AppDestination) {
        navController.navigate(direction)
    }

    override fun navigateUp(): Boolean = navController.navigateUp()
}

fun NavHostController.toAppNavigator(): AppNavigator = NavControllerAppNavigator(this)

val LocalNavigator = staticCompositionLocalOf<AppNavigator> { error("No navigator is available") }

@Composable
fun ProvideNavigator(
    navigator: AppNavigator,
    content: @Composable () -> Unit,
) {
    CompositionLocalProvider(LocalNavigator provides navigator, content = content)
}
