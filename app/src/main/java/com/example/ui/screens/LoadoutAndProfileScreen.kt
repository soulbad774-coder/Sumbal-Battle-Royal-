package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.MilitaryTech
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.model.CharacterModelId
import com.example.model.PlayerProfile
import com.example.model.UiState
import com.example.model.WeaponSkinId
import com.example.ui.theme.ArmorEmerald
import com.example.ui.theme.CombatCrimson
import com.example.ui.theme.JhelumBright
import com.example.ui.theme.JhelumTeal
import com.example.ui.theme.SaffronGold
import com.example.ui.theme.TacticalSlate800
import com.example.ui.theme.TacticalSlate950
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.viewmodel.SumbalViewModel

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LoadoutAndProfileScreen(
    viewModel: SumbalViewModel,
    onSignOutOrSwitch: () -> Unit,
    modifier: Modifier = Modifier
) {
    val profileState by viewModel.profileState.collectAsState()
    val historyState by viewModel.matchHistoryState.collectAsState()
    val friendsState by viewModel.friendsState.collectAsState()

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(modifier = Modifier.widthIn(max = 980.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("OPERATOR PROFILE, ARMORY & CLOUD FRIENDS", style = MaterialTheme.typography.titleLarge, color = SaffronGold)

            when (val pState = profileState) {
                is UiState.Loading -> CircularProgressIndicator(color = SaffronGold)
                is UiState.Error -> Text(pState.message, color = CombatCrimson)
                is UiState.Success -> {
                    val profile = pState.data
                    var callsignInput by remember(profile.callsign) { mutableStateOf(profile.callsign) }
                    var selectedChar by remember(profile.characterSkin) {
                        mutableStateOf(enumValues<CharacterModelId>().firstOrNull { it.name == profile.characterSkin } ?: CharacterModelId.ZAIN_STRIKER)
                    }
                    var selectedWeap by remember(profile.weaponSkin) {
                        mutableStateOf(enumValues<WeaponSkinId>().firstOrNull { it.name == profile.weaponSkin } ?: WeaponSkinId.CHINAR_GOLD)
                    }

                    // Profile Stats Summary
                    SectionCard("CAREER STATS (${profile.playerTag})") {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            StatCol("LEVEL", "${profile.level}")
                            StatCol("RANK", profile.rankTier)
                            StatCol("WINS", "${profile.wins}")
                            StatCol("KILLS", "${profile.kills}")
                            StatCol("MATCHES", "${profile.matchesPlayed}")
                        }
                        Spacer(Modifier.height(8.dp))
                        Text("UID: ${profile.userId}", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                        Spacer(Modifier.height(6.dp))
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            profile.achievements.forEach { ach ->
                                Surface(color = TacticalSlate800, shape = RoundedCornerShape(6.dp)) {
                                    Row(modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Default.MilitaryTech, contentDescription = null, tint = SaffronGold, modifier = Modifier.size(14.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text(ach, style = MaterialTheme.typography.labelSmall, color = TextPrimary)
                                    }
                                }
                            }
                        }
                    }

                    // Character & Weapon Skin Customization
                    SectionCard("CHARACTER & WEAPON CUSTOMIZATION") {
                        OutlinedTextField(
                            value = callsignInput,
                            onValueChange = { callsignInput = it.take(24) },
                            label = { Text("Operator Callsign") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("loadout_callsign_input")
                        )
                        Spacer(Modifier.height(10.dp))
                        Text("Playable Character Model (Male & Female)", style = MaterialTheme.typography.labelMedium, color = TextSecondary)
                        Spacer(Modifier.height(4.dp))
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            CharacterModelId.entries.forEach { ch ->
                                FilterChip(
                                    selected = selectedChar == ch,
                                    onClick = { selectedChar = ch },
                                    leadingIcon = {
                                        Box(
                                            modifier = Modifier
                                                .size(14.dp)
                                                .background(Color(ch.accentColor.first, ch.accentColor.second, ch.accentColor.third), CircleShape)
                                        )
                                    },
                                    label = { Text(ch.displayName) },
                                    modifier = Modifier.minimumInteractiveComponentSize().testTag("char_chip_${ch.name.lowercase()}")
                                )
                            }
                        }
                        Text(selectedChar.bio, style = MaterialTheme.typography.bodySmall, color = JhelumBright)

                        Spacer(Modifier.height(10.dp))
                        Text("Weapon Finish & Skin", style = MaterialTheme.typography.labelMedium, color = TextSecondary)
                        Spacer(Modifier.height(4.dp))
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            WeaponSkinId.entries.forEach { sk ->
                                FilterChip(
                                    selected = selectedWeap == sk,
                                    onClick = { selectedWeap = sk },
                                    leadingIcon = {
                                        Box(
                                            modifier = Modifier
                                                .size(14.dp)
                                                .background(Color(sk.tint.first, sk.tint.second, sk.tint.third), CircleShape)
                                        )
                                    },
                                    label = { Text(sk.label) },
                                    modifier = Modifier.minimumInteractiveComponentSize().testTag("weapon_skin_chip_${sk.name.lowercase()}")
                                )
                            }
                        }

                        Spacer(Modifier.height(10.dp))
                        Button(
                            onClick = { viewModel.updateLoadout(callsignInput, selectedChar, selectedWeap) },
                            colors = ButtonDefaults.buttonColors(containerColor = SaffronGold),
                            modifier = Modifier.fillMaxWidth().testTag("save_loadout_button")
                        ) {
                            Text("SAVE LOADOUT & CALLSIGN", color = TacticalSlate950)
                        }
                    }

                    // Cloud Friends
                    SectionCard("FRIENDS LIST") {
                        if (!viewModel.isCloudSignedIn) {
                            Text("Sign in with Google to add persistent cloud friends.", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                        } else {
                            var friendUidInput by remember { mutableStateOf("") }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                OutlinedTextField(
                                    value = friendUidInput,
                                    onValueChange = { friendUidInput = it },
                                    label = { Text("Friend UID") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f).testTag("add_friend_uid_input")
                                )
                                Button(
                                    onClick = { viewModel.addFriend(friendUidInput); friendUidInput = "" },
                                    colors = ButtonDefaults.buttonColors(containerColor = JhelumTeal),
                                    modifier = Modifier.height(52.dp).testTag("add_friend_button")
                                ) {
                                    Icon(Icons.Default.PersonAdd, contentDescription = "Add Friend", tint = TacticalSlate950)
                                }
                            }
                            Spacer(Modifier.height(8.dp))
                            when (val fs = friendsState) {
                                is UiState.Success -> {
                                    if (fs.data.isEmpty()) Text("No friends added yet.", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                                    fs.data.forEach { f ->
                                        Row(
                                            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text("${f.friendCallsign} (${f.friendTag}) • ${f.friendRank}", color = TextPrimary)
                                            IconButton(onClick = { viewModel.removeFriend(f.friendUid) }) {
                                                Icon(Icons.Default.Delete, contentDescription = "Remove Friend", tint = CombatCrimson)
                                            }
                                        }
                                    }
                                }
                                is UiState.Loading -> CircularProgressIndicator(modifier = Modifier.size(20.dp))
                                is UiState.Error -> Text(fs.message, color = CombatCrimson)
                            }
                        }
                    }

                    // Recent Matches
                    SectionCard("RECENT MATCH HISTORY") {
                        when (val hs = historyState) {
                            is UiState.Success -> {
                                if (hs.data.isEmpty()) {
                                    Text("Play matches to record cloud telemetry here.", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                                } else {
                                    hs.data.take(6).forEach { rec ->
                                        Row(
                                            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text("${rec.mode} • #${rec.placement}", color = if (rec.won) ArmorEmerald else TextPrimary)
                                            Text("${rec.kills} Kills • ${rec.damage} DMG • +${rec.xpEarned} XP", color = SaffronGold, style = MaterialTheme.typography.bodySmall)
                                        }
                                    }
                                }
                            }
                            is UiState.Loading -> CircularProgressIndicator(modifier = Modifier.size(20.dp))
                            is UiState.Error -> Text(hs.message, color = CombatCrimson)
                        }
                    }

                    OutlinedButton(
                        onClick = onSignOutOrSwitch,
                        modifier = Modifier.fillMaxWidth().testTag("sign_out_button")
                    ) {
                        Text(if (viewModel.isCloudSignedIn) "SIGN OUT OF GOOGLE" else "SWITCH TO GOOGLE CLOUD SIGN-IN")
                    }
                }
            }
        }
    }
}

@Composable
private fun StatCol(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, style = MaterialTheme.typography.titleMedium, color = SaffronGold)
        Text(label, style = MaterialTheme.typography.labelSmall, color = TextSecondary)
    }
}
