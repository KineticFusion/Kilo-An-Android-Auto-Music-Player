package com.example.kilo.ui.help

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.kilo.ui.sunpop.LocalSunpopPalette

private data class FaqItem(
    val id: String,
    val category: String,
    val question: String,
    val answer: String,
    val pinned: Boolean = false,
    val safeBadge: Boolean = false,
    val actionLabel: String? = null,
    val onAction: ((android.content.Context) -> Unit)? = null
)

private val FAQ_CATEGORIES = listOf(
    "All",
    "Android Auto",
    "Spotify & Hybrid",
    "Safety & Privacy",
    "Lyrics & Karaoke",
    "Playback & Battery"
)

private val KILO_FAQ_ITEMS = listOf(
    FaqItem(
        id = "q1",
        category = "Android Auto",
        question = "Kilo isn't showing up in Android Auto ('nothing happens') \u2014 how do I add it?",
        answer = "Live Car Lyrics: ON (Displays synced lyrics on your car screen automatically as soon as you connect).\n\n" +
            "100% Safe One-Time Setup: Because Kilo is a free, open-source app installed outside the Google Play Store, Android Auto hides it by default until you allow sideloaded apps. Turning on Unknown Sources inside Android Auto is 100% safe\u2014it only lets apps already installed on your phone appear on your car screen:\n\n" +
            "1. Tap Open Android Auto Settings below (or open your phone's Settings \u2192 search Android Auto).\n" +
            "2. Scroll all the way to the bottom and tap Version 10 times rapidly, then tap OK on \"Allow development settings?\".\n" +
            "3. Tap the three-dot menu (\u22EE) in the top-right corner \u2192 Developer settings \u2192 check Unknown sources.\n" +
            "4. Go back one screen \u2192 tap Customize launcher \u2192 check the box next to Kilo (drag it to the top for quick access), then reconnect your phone to your car.",
        pinned = true,
        safeBadge = true,
        actionLabel = "Open Android Auto Settings \u2197",
        onAction = { ctx -> openAndroidAutoSettings(ctx) }
    ),
    FaqItem(
        id = "q2",
        category = "Safety & Privacy",
        question = "Is my Spotify or Google account safe? Could I get banned?",
        answer = "Kilo is 100% open-source and never sends your cookies, tokens, or password to any third-party server\u2014your session stays strictly encrypted on your own device and talks directly to Spotify and YouTube Music. While no bans have been reported from normal personal listening, using a third-party client technically falls outside official platform terms, so you can always use a secondary account if you want zero risk."
    ),
    FaqItem(
        id = "q3",
        category = "Safety & Privacy",
        question = "Why isn't Kilo on the Google Play Store, and is the APK safe to install?",
        answer = "Google Play policies do not allow third-party YouTube Music clients on the Play Store. Every official Kilo APK is built transparently from our public GitHub repository and hosted only on our official GitHub Releases and website\u2014avoid downloading re-uploaded APKs from unknown third-party sites."
    ),
    FaqItem(
        id = "q4",
        category = "Spotify & Hybrid",
        question = "How does Hybrid Mode work without Spotify Premium or a Developer Key?",
        answer = "When you sign into Spotify inside Kilo's built-in browser, Kilo loads your real Spotify Home mixes, playlists, folders, and Liked Songs\u2014no Spotify Premium plan or Developer API key required. When you tap a track, Kilo matches its title, artist, and exact duration to a high-bitrate stream automatically, while keeping your Spotify Likes and playlists synced two-ways."
    ),
    FaqItem(
        id = "q5",
        category = "Spotify & Hybrid",
        question = "A Spotify song played a remix, slowed edit, or wrong video \u2014 how do I fix it?",
        answer = "Open Now Playing, tap the three-dot menu (\u22EE), and select Change YouTube Version. You can search alternative uploads or paste any YouTube / YouTube Music link directly. Kilo saves your pinned version permanently so that track always plays the exact audio you picked."
    ),
    FaqItem(
        id = "q6",
        category = "Spotify & Hybrid",
        question = "Why does Spotify say 'Session expired' or show 0 playlists after a while?",
        answer = "Spotify periodically rotates web-player session tokens for security. If your session expires, open Library \u2192 Spotify (or You \u2192 Integrations \u2192 Spotify) and tap Re-login to refresh your session in seconds\u2014your cached playlists, pinned song versions, and local downloads stay untouched."
    ),
    FaqItem(
        id = "q7",
        category = "Spotify & Hybrid",
        question = "Why do large 500+ song Spotify playlists load in pages instead of all at once?",
        answer = "Resolving hundreds of tracks upfront would freeze playback for seconds. Kilo uses a Paged Queue Engine that starts your selected song in under a second and resolves upcoming tracks smoothly in the background as you listen or skip."
    ),
    FaqItem(
        id = "q8",
        category = "Lyrics & Karaoke",
        question = "How does Sing Mode (AI Karaoke) work, and does it work offline?",
        answer = "Tap Sing on Now Playing or the mini-player to strip vocals directly on your device using Kilo's AI engine (MDX-Net Lite / Spleeter FP16). Processing runs across the entire song in the background even if you switch tabs or seek, works 100% offline on cached/downloaded tracks, and remembers your Pitch Shift per song."
    ),
    FaqItem(
        id = "q9",
        category = "Lyrics & Karaoke",
        question = "How do I translate lyrics into English or another language offline?",
        answer = "Open the Lyrics screen and tap the Translate chip (or go to Settings \u00B7 Offline Translation Languages) to download a ~30 MB language pack once. After that, Kilo automatically detects any song's language and renders synced translations beneath each lyric line 100% offline."
    ),
    FaqItem(
        id = "q10",
        category = "Lyrics & Karaoke",
        question = "Lyrics are slightly out of sync on Bluetooth earphones or my car \u2014 how do I adjust timing?",
        answer = "Bluetooth codecs and car head units often add 150\u2013400ms of audio latency. Open the Lyrics screen controls and adjust the Lyrics Timing Offset (\u00B1ms) to nudge lyrics earlier or later so every line hits right on beat."
    ),
    FaqItem(
        id = "q11",
        category = "Playback & Battery",
        question = "Why is 'Add to Queue' unavailable when playing Radio or Auto-Mixes?",
        answer = "Endless Radio and Auto-Mix queues generate new tracks continuously, so there is no fixed end of the queue to append to. Use Play Next from any track's menu to insert a song immediately after what is currently playing."
    ),
    FaqItem(
        id = "q12",
        category = "Playback & Battery",
        question = "Music stops or AI Karaoke pauses when I lock my screen \u2014 how do I fix background kills?",
        answer = "Many Android phones (Xiaomi, Samsung, Oppo, Vivo, Lenovo) aggressively restrict background apps when the screen turns off. Open Kilo's App Info below, tap Battery, and select Unrestricted (or Don't optimize) so playback and background AI processing never get interrupted.",
        actionLabel = "Open Kilo Battery Settings \u2197",
        onAction = { ctx -> openKiloAppSettings(ctx) }
    )
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun KiloHelpFaqSheet(
    accent: Color,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var query by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf("All") }
    var expandedIds by remember { mutableStateOf(setOf("q1")) }

    val filteredItems = remember(query, selectedCategory) {
        val q = query.trim().lowercase()
        KILO_FAQ_ITEMS.filter { item ->
            val catMatch = selectedCategory == "All" || item.category == selectedCategory
            val queryMatch = q.isEmpty() ||
                item.question.lowercase().contains(q) ||
                item.answer.lowercase().contains(q) ||
                item.category.lowercase().contains(q)
            catMatch && queryMatch
        }
    }

    val p = LocalSunpopPalette.current
    val sheetAccent = if (accent == Color.Unspecified) p.ctaFill else accent
    val onAccent = if (sheetAccent.luminance() > 0.55f) Color(0xFF151826) else Color.White

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = p.elevated,
        contentColor = p.ink
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 680.dp)
                .navigationBarsPadding()
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Help & FAQ",
                        color = p.ink,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Text(
                        text = "Answers for Hybrid Playback, Android Auto, Spotify & Karaoke",
                        color = p.mutedInk,
                        fontSize = 12.sp
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close", tint = p.ink)
                }
            }

            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Search questions or keywords\u2026", color = p.mutedInk, fontSize = 13.sp) },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = sheetAccent) },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = sheetAccent,
                    unfocusedBorderColor = p.rimBottom,
                    focusedTextColor = p.ink,
                    unfocusedTextColor = p.ink,
                    cursorColor = sheetAccent,
                    focusedContainerColor = p.glassFill,
                    unfocusedContainerColor = p.glassFill
                ),
                modifier = Modifier.fillMaxWidth()
            )

            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(horizontal = 2.dp)
            ) {
                items(FAQ_CATEGORIES, key = { it }) { cat ->
                    val active = selectedCategory == cat
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(if (active) sheetAccent else p.glassFill)
                            .border(1.dp, if (active) sheetAccent else p.rimBottom, RoundedCornerShape(999.dp))
                            .clickable { selectedCategory = cat }
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = cat,
                            color = if (active) onAccent else p.ink,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(bottom = 20.dp)
            ) {
                items(filteredItems, key = { it.id }) { item ->
                    val isExpanded = item.id in expandedIds
                    val chevronRotation by animateFloatAsState(
                        targetValue = if (isExpanded) 180f else 0f,
                        label = "faqChevron"
                    )
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(18.dp))
                            .background(p.glassFill)
                            .border(
                                1.dp,
                                if (item.pinned) sheetAccent.copy(alpha = 0.55f) else p.rimBottom,
                                RoundedCornerShape(18.dp)
                            )
                            .clickable {
                                expandedIds = if (isExpanded) expandedIds - item.id else expandedIds + item.id
                            }
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (item.pinned || item.safeBadge) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (item.pinned) {
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(999.dp))
                                            .background(sheetAccent.copy(alpha = 0.18f))
                                            .padding(horizontal = 8.dp, vertical = 3.dp)
                                    ) {
                                        Text("Most Asked", color = sheetAccent, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                                if (item.safeBadge) {
                                    Row(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(999.dp))
                                            .background(Color(0xFF10B981).copy(alpha = 0.18f))
                                            .padding(horizontal = 8.dp, vertical = 3.dp),
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            Icons.Rounded.VerifiedUser,
                                            contentDescription = null,
                                            tint = Color(0xFF059669),
                                            modifier = Modifier.size(12.dp)
                                        )
                                        Text("100% Safe", color = Color(0xFF059669), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = item.question,
                                color = p.ink,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.weight(1f)
                            )
                            Icon(
                                imageVector = Icons.Rounded.ExpandMore,
                                contentDescription = null,
                                tint = p.mutedInk,
                                modifier = Modifier.graphicsLayer { rotationZ = chevronRotation }
                            )
                        }

                        AnimatedVisibility(visible = isExpanded) {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text(
                                    text = item.answer,
                                    color = p.mutedInk,
                                    fontSize = 13.sp,
                                    lineHeight = 19.sp
                                )
                                if (item.actionLabel != null && item.onAction != null) {
                                    Button(
                                        onClick = { item.onAction.invoke(context) },
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = sheetAccent,
                                            contentColor = onAccent
                                        ),
                                        shape = RoundedCornerShape(14.dp)
                                    ) {
                                        Text(item.actionLabel, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(4.dp))
        }
    }
}
