package com.huanchengfly.tieba.post.ui.page.webview

import android.content.Intent
import java.net.URI
import java.util.Locale

private const val DANGEROUS_URI_PERMISSION_FLAGS: Int =
    Intent.FLAG_GRANT_READ_URI_PERMISSION or
        Intent.FLAG_GRANT_WRITE_URI_PERMISSION or
        Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION or
        Intent.FLAG_GRANT_PREFIX_URI_PERMISSION

private fun normalizeHost(host: String?): String {
    return host?.trim()?.lowercase(Locale.ROOT).orEmpty()
}

fun matchesHostOrSubdomain(host: String?, domain: String): Boolean {
    val normalizedHost = normalizeHost(host)
    val normalizedDomain = normalizeHost(domain)
    if (normalizedHost.isEmpty() || normalizedHost.startsWith(".") || normalizedDomain.isEmpty()) {
        return false
    }
    return normalizedHost == normalizedDomain || normalizedHost.endsWith(".$normalizedDomain")
}

fun isTiebaHost(host: String): Boolean {
    return matchesHostOrSubdomain(host, "wapp.baidu.com") ||
        matchesHostOrSubdomain(host, "tieba.baidu.com") ||
        matchesHostOrSubdomain(host, "tiebac.baidu.com")
}

fun isInternalHost(host: String): Boolean {
    return isTiebaHost(host) ||
        matchesHostOrSubdomain(host, "wappass.baidu.com") ||
        matchesHostOrSubdomain(host, "ufosdk.baidu.com") ||
        matchesHostOrSubdomain(host, "m.help.baidu.com")
}

fun isSafeHttpScheme(scheme: String?): Boolean {
    val normalized = scheme?.trim()?.lowercase(Locale.ROOT) ?: return false
    return normalized == "http" || normalized == "https"
}

fun isSafeHttpUrl(url: String?): Boolean {
    val trimmed = url?.trim() ?: return false
    if (trimmed.isEmpty() || trimmed.any { it < ' ' }) return false

    val lower = trimmed.lowercase(Locale.ROOT)
    val schemePrefix = when {
        lower.startsWith("https://") -> "https://"
        lower.startsWith("http://") -> "http://"
        else -> return false
    }

    val remainder = trimmed.substring(schemePrefix.length)
    val authorityEnd = remainder.indexOfFirst { it == '/' || it == '?' || it == '#' }
    val authority = if (authorityEnd == -1) remainder else remainder.substring(0, authorityEnd)
    if (authority.isEmpty()) return false

    val parsedUri = runCatching { URI(trimmed) }.getOrNull()
        ?: runCatching { URI(schemePrefix + authority) }.getOrNull()
        ?: return false

    return isSafeHttpScheme(parsedUri.scheme) && !parsedUri.host.isNullOrBlank()
}

internal fun stripDangerousIntentFlags(flags: Int): Int {
    return flags and DANGEROUS_URI_PERMISSION_FLAGS.inv()
}

internal fun isExternalPackageAllowed(
    targetPackage: String?,
    resolvedPackages: Collection<String>,
    ownPackageName: String,
): Boolean {
    if (ownPackageName.isBlank()) return false
    if (!targetPackage.isNullOrBlank() && targetPackage.equals(ownPackageName, ignoreCase = true)) {
        return false
    }
    if (resolvedPackages.isEmpty()) return false
    return resolvedPackages.any { !it.equals(ownPackageName, ignoreCase = true) }
}

internal fun isAllowedExternalIntentAction(action: String?): Boolean {
    return action.isNullOrBlank() || action == Intent.ACTION_VIEW
}

internal fun buildExternalLaunchPermissionKey(
    host: String,
    scheme: String?,
    targetPackage: String?,
    resolvedPackages: Collection<String>,
): String {
    val normalizedHost = normalizeHost(host)
    val normalizedScheme = scheme?.trim()?.lowercase(Locale.ROOT).orEmpty()
    val normalizedTarget = targetPackage?.trim()?.lowercase(Locale.ROOT).orEmpty()
    val packageScope = if (normalizedTarget.isNotEmpty()) {
        normalizedTarget
    } else {
        resolvedPackages
            .mapNotNull { it.trim().lowercase(Locale.ROOT).takeIf(String::isNotEmpty) }
            .distinct()
            .sorted()
            .joinToString(",")
            .ifEmpty { "unknown" }
    }
    return "${normalizedHost}_${normalizedScheme}_${packageScope}"
}

fun sanitizeExternalIntent(uri: String, ownPackageName: String): Intent? {
    val intent = runCatching {
        Intent.parseUri(uri, Intent.URI_INTENT_SCHEME)
    }.getOrNull() ?: return null

    if (!isAllowedExternalIntentAction(intent.action)) {
        return null
    }
    intent.action = Intent.ACTION_VIEW
    intent.component = null
    intent.selector = null
    intent.flags = stripDangerousIntentFlags(intent.flags)
    intent.addCategory(Intent.CATEGORY_BROWSABLE)

    val targetPackage = intent.`package`
    if (!targetPackage.isNullOrBlank() && targetPackage.equals(ownPackageName, ignoreCase = true)) {
        return null
    }
    return intent
}
