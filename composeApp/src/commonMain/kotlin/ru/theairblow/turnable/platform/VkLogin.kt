package ru.theairblow.turnable.platform

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/** True where the app can open VK's login page itself and read the `p` cookie back. */
expect val vkWebLogin: Boolean

/**
 * Opens https://vk.ru and hands [onCookie] the `p` cookie of login.vk.ru as soon as the user signs in.
 * Only used where [vkWebLogin] is true.
 */
@Composable
expect fun VkLoginWebView(onCookie: (String) -> Unit, modifier: Modifier)
