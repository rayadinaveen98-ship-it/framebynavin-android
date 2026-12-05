package com.framebynavin.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.framebynavin.app.R

/** Screen 04 / D15. Presentation only; the V23 account state remains authoritative. */
internal object P4StudioIdentityPolicy {
    data class Geometry(val markDp: Float, val centerY: Float, val headerFraction: Float)
    fun geometry(compact: Float): Geometry {
        val p = compact.coerceIn(0f, 1f)
        return Geometry(130f - 44f * p, 156f - 70.2f * p, .36f - .15f * p)
    }
    data class Preview(val initial: String, val name: String, val handle: String)
    fun preview(displayName: String, username: String): Preview {
        val name = displayName.trim()
        // Preserve the first whole code point (including supplementary Unicode).
        val initial = if (name.isEmpty()) "C" else
            String(Character.toChars(name.codePointAt(0))).uppercase()
        return Preview(initial, name.ifBlank { "Your name" },
            "@" + username.ifBlank { "yourusername" })
    }
    fun canClaim(enabled: Boolean, busy: Boolean, hasSession: Boolean,
        displayName: String, username: String): Boolean =
        enabled && !busy && hasSession && displayName.trim().isNotBlank() &&
            P4AccountEntryPolicy.usernameAllowed(username)
    fun googleLabel(busy: Boolean, verifying: Boolean): String = when {
        !busy -> "Continue with Google"
        verifying -> "Verifying account…"
        else -> "Connecting…"
    }
}

private val identityText = P6OpeningPalette.foreground
private val identityMuted = P6OpeningPalette.supporting
private val identityIvory = P6OpeningPalette.foreground
private val identityInk = P6OpeningPalette.background

@Composable
private fun IdentityHeadline(title: String, description: String, compact: Boolean = false) {
    Text(title, color = identityText, fontSize = if (compact) 27.sp else 30.sp,
        lineHeight = if (compact) 33.sp else 37.sp,
        fontWeight = FontWeight.SemiBold, letterSpacing = (-1.2).sp,
        textAlign = TextAlign.Center)
    Spacer(Modifier.height(if (compact) 11.dp else 15.dp))
    Text(description, color = identityMuted, fontSize = 14.sp, lineHeight = 21.sp,
        textAlign = TextAlign.Center)
}

@Composable
private fun IdentityFeedback(error: String?) {
    if (error.isNullOrBlank()) return
    Spacer(Modifier.height(16.dp))
    Surface(
        modifier = Modifier.fillMaxWidth().testTag("p4-account-error")
            .semantics { liveRegion = LiveRegionMode.Polite },
        shape = RoundedCornerShape(12.dp), color = Color.White.copy(alpha = .025f),
        border = BorderStroke(1.dp, Color(0xFF633934)),
    ) {
        Text(error, color = identityText, fontSize = 13.sp, lineHeight = 19.sp,
            modifier = Modifier.padding(14.dp))
    }
}

@Composable
private fun IdentityPrimary(
    label: String, tag: String, enabled: Boolean, onClick: () -> Unit,
) {
    Button(onClick = onClick, enabled = enabled,
        modifier = Modifier.fillMaxWidth().heightIn(min = 54.dp).testTag(tag),
        colors = ButtonDefaults.buttonColors(containerColor = identityIvory,
            contentColor = identityInk, disabledContainerColor = identityIvory.copy(alpha = .38f),
            disabledContentColor = identityInk.copy(alpha = .8f)),
        shape = RoundedCornerShape(14.dp),
    ) {
        Text(label, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
    }
}

@Composable
internal fun P4StudioIdentityContent(
    screen: P4AccountEntryStep, enabled: Boolean, busy: Boolean, verifying: Boolean,
    reduced: Boolean, error: String?, displayName: String, username: String,
    hasSession: Boolean, onDisplayNameChange: (String) -> Unit, onUsernameChange: (String) -> Unit,
    onGoogle: () -> Unit, onReviewCreate: () -> Unit, onClaimCreatorId: () -> Unit,
) {
    Column(Modifier.widthIn(max = 420.dp).fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally) {
        when (screen) {
            P4AccountEntryStep.SIGN_UP -> {
                IdentityHeadline("Create your\naccount.", "Give your creative journey\na place of its own.")
                Spacer(Modifier.height(34.dp))
                Button(
                    onClick = onGoogle, enabled = enabled && !busy,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 54.dp)
                        .testTag("p4-sign-up-google").semantics { liveRegion = LiveRegionMode.Polite },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFFF2F2F2), contentColor = Color(0xFF1F1F1F),
                        disabledContainerColor = Color(0xFFF2F2F2), disabledContentColor = Color(0xFF1F1F1F)),
                    shape = RoundedCornerShape(14.dp), border = BorderStroke(1.dp, Color(0xFFDDDDDD)),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                ) {
                    if (busy) {
                        if (!reduced) {
                            CircularProgressIndicator(Modifier.size(19.dp), color = Color(0xFF1F1F1F), strokeWidth = 2.dp)
                            Spacer(Modifier.width(10.dp))
                        }
                    } else {
                        Image(painterResource(R.drawable.p4_google_signin_g), contentDescription = null,
                            modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(10.dp))
                    }
                    Text(P4StudioIdentityPolicy.googleLabel(busy, verifying),
                        fontSize = 14.sp, fontWeight = FontWeight.Medium, textAlign = TextAlign.Center)
                }
                Spacer(Modifier.height(22.dp))
                Text("Already have a Backlot account? We'll return you to your existing identity.",
                    color = identityMuted, fontSize = 13.sp, lineHeight = 19.sp,
                    textAlign = TextAlign.Center, modifier = Modifier.padding(horizontal = 10.dp))
            }
            P4AccountEntryStep.ACCOUNT_REVIEW -> {
                IdentityHeadline("Complete your\nidentity.",
                    "Google is connected, but your Backlot Creator ID hasn't been set up yet.")
                Spacer(Modifier.height(34.dp))
                IdentityPrimary("Create account", "p4-review-create-account",
                    enabled && !busy && hasSession, onReviewCreate)
                Spacer(Modifier.height(22.dp))
                Text("Your existing Google identity will be used.",
                    color = identityMuted, fontSize = 13.sp, lineHeight = 19.sp,
                    textAlign = TextAlign.Center)
            }
            P4AccountEntryStep.CREATOR_ID -> {
                IdentityHeadline("Make it yours.", "Choose the identity for your Backlot profile.", compact = true)
                Spacer(Modifier.height(18.dp))
                val preview = P4StudioIdentityPolicy.preview(displayName, username)
                Surface(Modifier.fillMaxWidth().testTag("p4-identity-preview"),
                    color = Color.White.copy(alpha = .02f),
                    border = BorderStroke(1.dp, P6OpeningPalette.line),
                    shape = RoundedCornerShape(14.dp)) {
                    Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(44.dp).clip(CircleShape).background(
                            Brush.linearGradient(listOf(Color(0xFF30281A), Color(0xFF30281A)))),
                            contentAlignment = Alignment.Center) {
                            Text(preview.initial, color = P6OpeningPalette.gold, fontSize = 18.sp,
                                fontWeight = FontWeight.Medium, maxLines = 1,
                                overflow = TextOverflow.Clip)
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(preview.name, color = identityText, fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            Spacer(Modifier.height(4.dp))
                            Text(preview.handle, color = identityMuted, fontSize = 12.sp,
                                maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
                Spacer(Modifier.height(18.dp))
                val fieldColors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = identityText, unfocusedTextColor = identityText,
                    focusedBorderColor = P6OpeningPalette.gold, unfocusedBorderColor = Color(0xFF534C43),
                    focusedLabelColor = P6OpeningPalette.gold, unfocusedLabelColor = identityMuted,
                    focusedContainerColor = Color.White.copy(alpha = .025f),
                    unfocusedContainerColor = Color.White.copy(alpha = .025f),
                    focusedPlaceholderColor = identityMuted, unfocusedPlaceholderColor = identityMuted,
                    cursorColor = P6OpeningPalette.gold,
                )
                OutlinedTextField(value = displayName, onValueChange = onDisplayNameChange,
                    enabled = enabled && !busy, singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("p4-display-name"),
                    label = { Text("Display name") }, placeholder = { Text("Your name") },
                    colors = fieldColors, shape = RoundedCornerShape(12.dp))
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(value = username, onValueChange = onUsernameChange,
                    enabled = enabled && !busy, singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("p4-username"),
                    label = { Text("Creator ID") }, prefix = { Text("@", color = identityMuted) },
                    placeholder = { Text("yourusername") },
                    supportingText = { Text("3–24 letters, numbers or underscores.", color = identityMuted) },
                    colors = fieldColors, shape = RoundedCornerShape(12.dp),
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                        capitalization = androidx.compose.ui.text.input.KeyboardCapitalization.None,
                        autoCorrect = false, imeAction = androidx.compose.ui.text.input.ImeAction.Done),
                )
                Spacer(Modifier.height(12.dp))
                IdentityPrimary(if (busy) "Creating…" else "Create account", "p4-create-account",
                    P4StudioIdentityPolicy.canClaim(enabled, busy, hasSession, displayName, username),
                    onClaimCreatorId)
            }
            else -> Unit
        }
        IdentityFeedback(error)
    }
}
