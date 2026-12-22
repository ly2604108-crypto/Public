package com.ibrahim.jax

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

data class JaxShortcutTile(
    val title: String,
    val command: String,
    val icon: ImageVector,
    val accent: Color
)

private val defaultJaxTiles = listOf(
    JaxShortcutTile("جاهزيه", "جاهزيه", Icons.Rounded.Speed, Color(0xFF00E676)),
    JaxShortcutTile("سيناريو", "سيناريو: إطلاق النسخة", Icons.Rounded.AltRoute, Color(0xFF00E5FF)),
    JaxShortcutTile("ربط", "ربط: HUD + ذاكرة", Icons.Rounded.Hub, Color(0xFFB388FF)),
    JaxShortcutTile("ماكرو", "ماكرو: جاهزيه > ربط: HUD + ذاكرة", Icons.Rounded.Bolt, Color(0xFFFFD166)),
    JaxShortcutTile("طقس المحويت", "طقس المحويت", Icons.Rounded.Cloud, Color(0xFF64B5F6)),
    JaxShortcutTile("مهامي", "مهامي", Icons.Rounded.Checklist, Color(0xFF81C784)),
    JaxShortcutTile("ملاحظاتي", "ملاحظاتي", Icons.Rounded.EditNote, Color(0xFFFFB74D)),
    JaxShortcutTile("حالة الجهاز", "حالة الجهاز", Icons.Rounded.PhoneAndroid, Color(0xFF4DD0E1)),
    JaxShortcutTile("واتساب", "افتح تطبيق واتساب", Icons.Rounded.Chat, Color(0xFF25D366))
)

@Composable
fun JaxTopModeIconsRow(
    isChatActive: Boolean,
    onOpenShortcuts: () -> Unit,
    onOpenChat: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Surface(
            onClick = onOpenShortcuts,
            shape = RoundedCornerShape(12.dp),
            color = Color(0xFF14222B),
            modifier = Modifier.border(1.dp, Color(0xFF00E676).copy(alpha = 0.5f), RoundedCornerShape(12.dp))
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(Icons.Rounded.Apps, contentDescription = "الاختصارات", tint = Color(0xFF00E676), modifier = Modifier.size(18.dp))
                Text("الاختصارات", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            }
        }

        Surface(
            onClick = onOpenChat,
            shape = RoundedCornerShape(12.dp),
            color = if (isChatActive) Color(0xFF00E676).copy(alpha = 0.22f) else Color(0xFF14222B),
            modifier = Modifier.border(
                1.dp,
                if (isChatActive) Color(0xFF00E676) else Color(0xFF00E5FF).copy(alpha = 0.45f),
                RoundedCornerShape(12.dp)
            )
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(Icons.Rounded.Forum, contentDescription = "المحادثة", tint = Color(0xFF00E5FF), modifier = Modifier.size(18.dp))
                Text("المحادثة", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
fun JaxAppGridShortcutsDialog(
    onDismiss: () -> Unit,
    onSelectCommand: (String) -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF0D141A),
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Rounded.Apps, contentDescription = null, tint = Color(0xFF00E676))
                Text("اختصارات JAX Ultra", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 17.sp)
            }
        },
        text = {
            LazyVerticalGrid(
                columns = GridCells.Fixed(3),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.heightIn(min = 240.dp, max = 380.dp)
            ) {
                items(defaultJaxTiles) { tile ->
                    Column(
                        modifier = Modifier
                            .background(Color(0xFF152029), RoundedCornerShape(14.dp))
                            .border(1.dp, tile.accent.copy(alpha = 0.35f), RoundedCornerShape(14.dp))
                            .clickable { onDismiss(); onSelectCommand(tile.command) }
                            .padding(vertical = 12.dp, horizontal = 6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .background(tile.accent.copy(alpha = 0.16f), RoundedCornerShape(12.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(tile.icon, contentDescription = tile.title, tint = tile.accent, modifier = Modifier.size(22.dp))
                        }
                        Text(tile.title, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("إغلاق", color = Color(0xFF00E676)) }
        }
    )
}
