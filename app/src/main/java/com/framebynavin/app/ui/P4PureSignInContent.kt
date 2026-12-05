package com.framebynavin.app.ui

import androidx.compose.animation.core.Easing
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.framebynavin.app.R

/** Screen 03 / D14. Reversible, content-only 360ms navigation. */
internal object P4SignInMotion {
    const val DURATION_MS = 360
    const val OUT_MS = 234
    const val IN_DELAY_MS = 90
    const val IN_MS = 270
    val easing = Easing { fraction ->
        val p = fraction.coerceIn(0f, 1f)
        p * p * p * (10f + p * (-15f + 6f * p))
    }
    fun label(busy: Boolean, verifying: Boolean) = when {
        !busy -> "Sign in with Google"
        verifying -> "Verifying account…"
        else -> "Connecting…"
    }
    data class Feedback(val title: String, val detail: String)
    fun feedback(error: String): Feedback = when (error) {
        "Google authentication cancelled." ->
            Feedback("Sign-in cancelled", "You can try again whenever you’re ready.")
        "Google authentication failed. Please retry." ->
            Feedback("Couldn’t sign in", error)
        else -> Feedback("Couldn’t complete sign-in", error)
    }
}

/** Presentation only: the caller retains Google Credential Manager, account
 * verification, recovery and all persisted state. No fake success or timeout. */
@Composable
internal fun P4PureSignInContent(
    busy: Boolean, verifying: Boolean, reduced: Boolean, enabled: Boolean,
    error: String?, onGoogle: () -> Unit,
) {
    val text = P6OpeningPalette.foreground
    val muted = P6OpeningPalette.supporting
    val googleNeutral = Color(0xFFF2F2F2)
    val googleInk = Color(0xFF1F1F1F)
    Column(Modifier.widthIn(max = 420.dp).fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally) {
        Text("Welcome back.", color = text, fontSize = 30.sp,
            lineHeight = 37.sp, fontWeight = FontWeight.SemiBold,
            letterSpacing = (-1.2).sp, textAlign = TextAlign.Center)
        Spacer(Modifier.height(15.dp))
        Text("Return to your creative space.\nSign in with your Google account.",
            color = muted, fontSize = 14.sp, lineHeight = 21.sp,
            textAlign = TextAlign.Center)
        Spacer(Modifier.height(34.dp))
        Button(
            onClick = onGoogle,
            enabled = enabled && !busy,
            modifier = Modifier.fillMaxWidth().heightIn(min = 54.dp)
                .testTag("p4-sign-in-google").semantics { liveRegion = LiveRegionMode.Polite },
            colors = ButtonDefaults.buttonColors(
                containerColor = googleNeutral, contentColor = googleInk,
                disabledContainerColor = googleNeutral, disabledContentColor = googleInk),
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(1.dp, Color(0xFFDDDDDD)),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
        ) {
            if (busy) {
                if (!reduced) {
                    CircularProgressIndicator(Modifier.size(19.dp), color = googleInk, strokeWidth = 2.dp)
                    Spacer(Modifier.width(10.dp))
                }
            } else {
                Image(painterResource(R.drawable.p4_google_signin_g), contentDescription = null,
                    modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(10.dp))
            }
            Text(P4SignInMotion.label(busy, verifying), fontSize = 14.sp,
                fontWeight = FontWeight.Medium, textAlign = TextAlign.Center)
        }
        Spacer(Modifier.height(22.dp))
        Text("Use the Google account associated with your Backlot identity.",
            color = muted, fontSize = 13.sp, lineHeight = 19.sp,
            textAlign = TextAlign.Center, modifier = Modifier.padding(horizontal = 10.dp))
        if (!error.isNullOrBlank()) {
            val feedback = P4SignInMotion.feedback(error)
            Spacer(Modifier.height(20.dp))
            Surface(
                modifier = Modifier.fillMaxWidth().testTag("p4-account-error")
                    .semantics { liveRegion = LiveRegionMode.Polite },
                shape = RoundedCornerShape(12.dp),
                color = Color.White.copy(alpha = .025f),
                border = BorderStroke(1.dp, Color(0xFF633934)),
            ) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(feedback.title, color = text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    Text(feedback.detail, color = muted, fontSize = 13.sp, lineHeight = 19.sp)
                }
            }
        }
    }
}
