package com.example.core

import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import org.json.JSONArray
import org.json.JSONObject

enum class OperationType(val value: String) {
    CREATE("create"),
    UPDATE("update"),
    DELETE("delete"),
    LIST("list"),
    GET("get"),
    WRITE("write"),
}

fun handleFirestoreError(
    exception: Throwable,
    operationType: OperationType,
    path: String?
): String {
    val causes = generateSequence(exception) { it.cause }
    val rootError = causes.firstOrNull { it is FirebaseFirestoreException }
        ?: causes.firstOrNull { it !is CancellationException }
        ?: exception

    val currentUser = try {
        Firebase.auth.currentUser
    } catch (_: Exception) {
        null
    }

    val providerInfoList = currentUser?.providerData?.map { provider ->
        JSONObject().apply {
            put("providerId", provider.providerId)
            put("email", provider.email)
        }
    } ?: emptyList()

    val authInfoJson = JSONObject().apply {
        put("userId", currentUser?.uid)
        put("email", currentUser?.email)
        put("emailVerified", currentUser?.isEmailVerified)
        put("tenantId", currentUser?.tenantId)
        put("providerInfo", JSONArray(providerInfoList))
    }

    val errorInfoJson = JSONObject().apply {
        put("error", rootError.message ?: rootError.toString())
        put("operationType", operationType.value)
        put("path", path)
        put("authInfo", authInfoJson)
    }

    val jsonString = errorInfoJson.toString()
    Log.e("FirestoreError", "Firestore Error: $jsonString")
    return jsonString
}

fun Throwable.userFriendlyMessage(
    fallback: String = "Operation failed. Please try again.",
    permissionDeniedMessage: String = "You do not have permission for this workspace action."
): String {
    val firestoreErr = generateSequence(this) { it.cause }
        .filterIsInstance<FirebaseFirestoreException>()
        .firstOrNull()
    return when {
        firestoreErr?.code == FirebaseFirestoreException.Code.PERMISSION_DENIED -> {
            val detail = firestoreErr.message.orEmpty()
            if (detail.contains("maximum of 1000 expressions", ignoreCase = true) ||
                detail.contains("evaluation error", ignoreCase = true)
            ) {
                "Unable to validate this save request right now. Please try again or contact support."
            } else {
                permissionDeniedMessage
            }
        }
        firestoreErr?.code == FirebaseFirestoreException.Code.UNAVAILABLE ->
            "Network unavailable. Changes will sync when reconnected."
        else -> firestoreErr?.message?.takeIf { it.isNotBlank() } ?: message?.takeIf { it.isNotBlank() } ?: fallback
    }
}
