package com.duressunlock.decoy

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/*
 * Two visual dialects, picked per app from the vendor of the real app whose icon the
 * decoy borrows: Samsung One UI (large centred titles, grouped rounded cards, text tabs)
 * and Google Material 3 (search pill / top bar with profile avatar, icon navigation bar).
 */

// ------------------------------------------------------------------ One UI

/** One UI window background: light grey / pure black, with cards on top. */
@Composable
fun oneUiBg(): Color = if (isDarkDecoy()) Color(0xFF000000) else Color(0xFFF2F2F2)

@Composable
fun oneUiCard(): Color = if (isDarkDecoy()) Color(0xFF171717) else Color(0xFFFFFFFF)

@Composable
fun oneUiSecondary(): Color = if (isDarkDecoy()) Color(0xFF9A9A9A) else Color(0xFF6E6E6E)

/** The big centred title One UI shows at the top of an un-scrolled list, plus its action row. */
@Composable
fun OneUiHeader(title: String, subtitle: String? = null, actions: @Composable RowScope.() -> Unit = {}) {
    Column(Modifier.fillMaxWidth()) {
        Column(
            Modifier.fillMaxWidth().height(250.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Text(title, fontSize = 38.sp, fontWeight = FontWeight.Normal, textAlign = TextAlign.Center)
            if (subtitle != null) {
                Spacer(Modifier.height(6.dp))
                Text(subtitle, fontSize = 14.sp, color = oneUiSecondary())
            }
        }
        Row(
            Modifier.fillMaxWidth().height(52.dp).padding(horizontal = 8.dp),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically,
            content = actions,
        )
    }
}

@Composable
fun OneUiAction(icon: ImageVector, desc: String, onClick: () -> Unit = {}) {
    Box(
        Modifier.size(48.dp).clip(CircleShape).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, desc, modifier = Modifier.size(24.dp)) }
}

/** A rounded group of rows. */
@Composable
fun OneUiCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier
            .padding(horizontal = 12.dp, vertical = 6.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(26.dp))
            .background(oneUiCard())
            .padding(vertical = 6.dp),
        content = content,
    )
}

@Composable
fun OneUiGroupLabel(text: String) {
    Text(
        text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = oneUiSecondary(),
        modifier = Modifier.padding(start = 28.dp, top = 14.dp, bottom = 4.dp),
    )
}

/** One UI bottom tabs: plain text, the selected one bold with a short underline. */
@Composable
fun OneUiTabs(labels: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    Row(
        Modifier.fillMaxWidth().background(oneUiBg()).height(64.dp).padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        labels.forEachIndexed { i, label ->
            val sel = i == selected
            Column(
                Modifier.weight(1f).clip(RoundedCornerShape(20.dp)).clickable { onSelect(i) }.padding(vertical = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    label,
                    fontSize = 15.sp,
                    fontWeight = if (sel) FontWeight.Bold else FontWeight.Normal,
                    color = if (sel) MaterialTheme.colorScheme.onSurface else oneUiSecondary(),
                )
                Spacer(Modifier.height(4.dp))
                Box(
                    Modifier.width(28.dp).height(2.dp).clip(CircleShape)
                        .background(if (sel) MaterialTheme.colorScheme.onSurface else Color.Transparent),
                )
            }
        }
    }
}

// ------------------------------------------------------------------ Google Material 3

/** Google-app search pill (Contacts, Phone, Gmail...) with the profile avatar at the end. */
@Composable
fun GoogleSearchBar(
    placeholder: String,
    leading: ImageVector,
    ownerName: String,
    onClick: () -> Unit = {},
    trailing: @Composable RowScope.() -> Unit = {},
) {
    Row(
        Modifier
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .fillMaxWidth()
            .height(56.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(leading, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.width(16.dp))
        Text(placeholder, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 16.sp, modifier = Modifier.weight(1f))
        trailing()
        Spacer(Modifier.width(8.dp))
        Avatar(ownerName, 0xFF5C6BC0.toInt(), size = 32.dp)
    }
}

/** Google top app bar: title at the start, actions and the profile avatar at the end. */
@Composable
fun GoogleTopBar(title: String, ownerName: String, actions: @Composable RowScope.() -> Unit = {}) {
    Row(
        Modifier.fillMaxWidth().height(64.dp).padding(start = 20.dp, end = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, fontSize = 22.sp, modifier = Modifier.weight(1f))
        actions()
        Spacer(Modifier.width(8.dp))
        Avatar(ownerName, 0xFF5C6BC0.toInt(), size = 32.dp)
    }
}

/** Material 3 navigation bar with icons and labels. */
@Composable
fun GoogleNavBar(items: List<Pair<String, ImageVector>>, selected: Int, onSelect: (Int) -> Unit) {
    NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainer) {
        items.forEachIndexed { i, (label, icon) ->
            NavigationBarItem(
                selected = i == selected,
                onClick = { onSelect(i) },
                icon = { Icon(icon, label) },
                label = { Text(label) },
            )
        }
    }
}
