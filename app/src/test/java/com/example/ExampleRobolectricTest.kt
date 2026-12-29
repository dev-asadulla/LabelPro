package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.core.userFriendlyMessage
import com.google.firebase.firestore.FirebaseFirestoreException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

  @Test
  fun `read string from context`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val appName = context.getString(R.string.app_name)
    assertTrue("Expected non-blank app_name", appName.isNotBlank())
  }

  @Test
  fun firestoreErrorHandler_distinguishesEvaluationErrorsFromPermissionDenials() {
    val realDenied = FirebaseFirestoreException(
      "Missing or insufficient permissions.",
      FirebaseFirestoreException.Code.PERMISSION_DENIED
    )
    assertEquals(
      "You do not have permission for this workspace action.",
      realDenied.userFriendlyMessage()
    )

    val exprLimitDenied = FirebaseFirestoreException(
      "PERMISSION_DENIED: Unable to evaluate the expression as the maximum of 1000 expressions to evaluate has been reached.",
      FirebaseFirestoreException.Code.PERMISSION_DENIED
    )
    assertEquals(
      "Unable to validate this save request right now. Please try again or contact support.",
      exprLimitDenied.userFriendlyMessage()
    )
  }
}
