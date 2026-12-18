package com.example.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.theme.ArmorEmerald
import com.example.ui.theme.CombatCrimson
import com.example.ui.theme.JhelumBright
import com.example.ui.theme.SaffronGold
import com.example.ui.theme.TacticalBorder
import com.example.ui.theme.TacticalSlate900
import com.example.ui.theme.TacticalSlate950
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun AuthScreen(
    isSigningIn: Boolean,
    authError: String?,
    onGoogleSignIn: () -> Unit,
    onContinueOfflineGuest: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(TacticalSlate950)
    ) {
        Image(
            painter = painterResource(id = R.drawable.img_sumbal_hero_1797595889927),
            contentDescription = "Sumbal Battle Royale Valley Battlefield",
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.horizontalGradient(
                        colors = listOf(
                            TacticalSlate950.copy(alpha = 0.88f),
                            TacticalSlate950.copy(alpha = 0.62f),
                            TacticalSlate950.copy(alpha = 0.94f)
                        )
                    )
                )
        )

        // Two-Column Landscape Layout
        Row(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 24.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(20.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Left Hero Branding Column
            Column(
                modifier = Modifier
                    .weight(0.50f)
                    .fillMaxHeight(),
                verticalArrangement = Arrangement.Center
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Image(
                        painter = painterResource(id = R.drawable.ic_sumbal_crest),
                        contentDescription = "Sumbal Battle Royale Emblem",
                        modifier = Modifier
                            .size(56.dp)
                            .clip(RoundedCornerShape(14.dp))
                    )
                    Spacer(Modifier.width(12.dp))
                    Surface(
                        color = ArmorEmerald.copy(alpha = 0.90f),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(
                            text = "REAL 3D KASHMIR BATTLEFIELD",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
                Spacer(Modifier.height(14.dp))
                Text(
                    text = "SUMBAL\nBATTLE ROYALE",
                    style = MaterialTheme.typography.displaySmall,
                    color = SaffronGold,
                    fontWeight = FontWeight.ExtraBold
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "2,000m Sumbal Valley • 750 Explorable G+0/G+1 Buildings • Jhelum River, Chinar Basin & Sumbal Lake",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextPrimary
                )
                Spacer(Modifier.height(14.dp))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    FeaturePill(Icons.Default.Public, "1,000m Radius Authentic Sumbal Map (3.14 km²)")
                    FeaturePill(Icons.Default.CloudDone, "Online Cloud, Wi-Fi Hotspot LAN & Bluetooth Multiplayer")
                    FeaturePill(Icons.Default.Shield, "50 Combatants • 14 Realistic Weapons • 4 Vehicles")
                }
            }

            // Right Glassmorphism Auth Card
            Surface(
                color = TacticalSlate900.copy(alpha = 0.90f),
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier
                    .weight(0.50f)
                    .border(1.5.dp, TacticalBorder, RoundedCornerShape(20.dp))
            ) {
                Column(
                    modifier = Modifier
                        .verticalScroll(rememberScrollState())
                        .padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "OPERATOR DEPLOYMENT",
                        style = MaterialTheme.typography.titleLarge,
                        color = TextPrimary,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Sign in to sync Career Rank, Armory Loadout & Friends, or jump straight into Offline Bots, Wi-Fi LAN & Bluetooth.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )

                    if (!authError.isNullOrBlank()) {
                        Surface(
                            color = CombatCrimson.copy(alpha = 0.18f),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = authError,
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0xFFFFB4AB),
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }

                    Button(
                        onClick = onGoogleSignIn,
                        enabled = !isSigningIn,
                        colors = ButtonDefaults.buttonColors(containerColor = SaffronGold),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("google_sign_in_button")
                    ) {
                        if (isSigningIn) {
                            CircularProgressIndicator(modifier = Modifier.size(22.dp), color = TacticalSlate950, strokeWidth = 2.5.dp)
                        } else {
                            Text(
                                text = "SIGN IN WITH GOOGLE",
                                style = MaterialTheme.typography.labelLarge,
                                color = TacticalSlate950,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    OutlinedButton(
                        onClick = onContinueOfflineGuest,
                        enabled = !isSigningIn,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("offline_guest_button")
                    ) {
                        Icon(Icons.Default.PlayArrow, contentDescription = null, tint = JhelumBright)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "PLAY OFFLINE / GUEST MODE",
                            style = MaterialTheme.typography.labelLarge,
                            color = TextPrimary
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FeaturePill(icon: ImageVector, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, contentDescription = null, tint = JhelumBright, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(8.dp))
        Text(label, style = MaterialTheme.typography.labelMedium, color = TextSecondary)
    }
}
