package com.roomcare.app.core.ui

import android.util.Log

/**
 * Controlled domain/validation error whose message is safe to display to end users.
 */
open class BusinessException(message: String) : IllegalStateException(message)

/**
 * Maps internal technical exceptions to user-friendly Vietnamese messages without leaking stack details.
 */
fun toUserFriendlyError(
    error: Throwable,
    fallback: String = "Không thể lưu thông tin. Vui lòng thử lại."
): String {
    if (error is BusinessException && !error.message.isNullOrBlank()) {
        return error.message!!
    }
    try {
        Log.w("NHPTro", "Handled error: ${error::class.java.simpleName}")
    } catch (_: Throwable) {
        // Running on JVM unit tests where android.util.Log is stubbed.
    }
    return fallback
}
