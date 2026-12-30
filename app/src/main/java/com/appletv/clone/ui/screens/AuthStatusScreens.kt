package com.appletv.clone.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage

private val Muted = Color(0xFF98989F)
private val Panel = Color(0xFF161618)
private val Green = Color(0xFF30D158)
private val Amber = Color(0xFFFF9F0A)
private val Red = Color(0xFFFF453A)

@Composable
fun SignedInScreen(name: String, email: String, photoUrl: String = "", onContinue: () -> Unit, onSwitch: () -> Unit) {
    StatusLayout(
        icon = Icons.Filled.Check, tint = Green,
        title = "You’re signed in", message = "Welcome back. Your account is ready.",
        primary = "Continue", onPrimary = onContinue,
        secondary = "Use a different account", onSecondary = onSwitch,
    ) {
        Row(Modifier.padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(44.dp).clip(CircleShape).background(Color(0xFF2C2C2E)), contentAlignment = Alignment.Center) {
                if (photoUrl.isNotBlank()) {
                    AsyncImage(
                        model = photoUrl,
                        contentDescription = name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    Text(name.take(1).uppercase(), color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                }
            }
            Spacer(Modifier.width(12.dp))
            Column {
                Text(name, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                Text(email, color = Muted, fontSize = 13.sp)
            }
        }
    }
}

@Composable
fun PendingApprovalScreen(email: String, rejected: Boolean, checking: Boolean, onCheck: () -> Unit, onBack: () -> Unit) {
    StatusLayout(
        icon = if (rejected) Icons.Filled.Close else Icons.Filled.Schedule,
        tint = if (rejected) Red else Amber,
        title = if (rejected) "Request declined" else "Approval pending",
        message = if (rejected) "The admin declined the request for $email."
        else "An admin needs to approve $email. Keep this screen open and you’ll be signed in automatically.",
        primary = if (rejected) "Back to sign in" else if (checking) "Checking…" else "Check approval status",
        onPrimary = if (rejected) onBack else onCheck,
        secondary = if (rejected) null else "Back to sign in", onSecondary = onBack,
    ) {
        Step("✓", Green, "Account created", "Your details were received")
        Step("2", if (rejected) Red else Amber, "Admin review", if (rejected) "Declined" else "Waiting for approval")
        Step("3", Muted, "Sign in", "Happens automatically once approved")
    }
}

@Composable
private fun Step(mark: String, color: Color, title: String, sub: String) {
    Row(Modifier.padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(mark, color = color, fontSize = 15.sp, fontWeight = FontWeight.Bold, modifier = Modifier.width(32.dp))
        Column {
            Text(title, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            Text(sub, color = Muted, fontSize = 12.sp)
        }
    }
}

@Composable
private fun StatusLayout(
    icon: ImageVector,
    tint: Color,
    title: String,
    message: String,
    primary: String,
    onPrimary: () -> Unit,
    secondary: String?,
    onSecondary: () -> Unit,
    panel: @Composable ColumnScope.() -> Unit,
) {
    Column(
        Modifier.fillMaxSize().background(Color.Black).clickable(enabled = false) {}
            .statusBarsPadding().navigationBarsPadding().padding(horizontal = 24.dp, vertical = 16.dp),
    ) {
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.height(72.dp))
            Box(Modifier.size(80.dp).clip(CircleShape).background(tint.copy(alpha = 0.18f)), contentAlignment = Alignment.Center) {
                Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(40.dp))
            }
            Spacer(Modifier.height(24.dp))
            Text(title, color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
            Spacer(Modifier.height(10.dp))
            Text(message, color = Muted, fontSize = 15.sp, lineHeight = 22.sp, textAlign = TextAlign.Center)
            Spacer(Modifier.height(32.dp))
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Panel).padding(horizontal = 16.dp, vertical = 4.dp),
                content = panel,
            )
        }
        Button(
            onClick = onPrimary,
            colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black),
            modifier = Modifier.fillMaxWidth().height(52.dp),
        ) { Text(primary, fontSize = 16.sp, fontWeight = FontWeight.SemiBold) }
        if (secondary != null) {
            TextButton(onClick = onSecondary, modifier = Modifier.fillMaxWidth()) {
                Text(secondary, color = Color(0xFF64B5FF), fontSize = 15.sp)
            }
        }
    }
}
