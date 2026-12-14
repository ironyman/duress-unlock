package com.duressunlock.decoy

import android.content.Context
import android.os.Build
import android.text.format.DateFormat
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

data class DecoyInsets(val top: Dp, val bottom: Dp)

val LocalInsets = staticCompositionLocalOf { DecoyInsets(24.dp, 24.dp) }

@Composable
fun isDarkDecoy(): Boolean = isSystemInDarkTheme()

@Composable
fun decoyColorScheme(): ColorScheme {
    val ctx = LocalContext.current
    val dark = isDarkDecoy()
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        if (dark) dynamicDarkColorScheme(ctx) else dynamicLightColorScheme(ctx)
    } else {
        if (dark) darkColorScheme() else lightColorScheme()
    }
}

fun systemDimen(ctx: Context, name: String, fallbackDp: Int): Int {
    val id = ctx.resources.getIdentifier(name, "dimen", "android")
    return if (id > 0) ctx.resources.getDimensionPixelSize(id)
    else (fallbackDp * ctx.resources.displayMetrics.density).toInt()
}

// ------------------------------------------------------------------ navigation

class NavStack<T>(root: T) {
    val stack = mutableStateListOf(root)
    var forward by mutableStateOf(true)
        private set
    val top: T get() = stack[stack.lastIndex]

    fun push(s: T) {
        forward = true
        stack.add(s)
    }

    fun pop(): Boolean {
        if (stack.size <= 1) return false
        forward = false
        stack.removeAt(stack.lastIndex)
        return true
    }

    fun replace(s: T) {
        forward = true
        stack[stack.lastIndex] = s
    }
}

@Composable
fun <T> rememberNavStack(root: T): NavStack<T> {
    val nav = remember { NavStack(root) }
    DecoyBackHandler(enabled = nav.stack.size > 1) { nav.pop() }
    return nav
}

@Composable
fun <T> NavHost(nav: NavStack<T>, content: @Composable (T) -> Unit) {
    AnimatedContent(
        targetState = nav.top,
        transitionSpec = {
            val dir = if (nav.forward) 1 else -1
            (slideInHorizontally(tween(260)) { it * dir / 4 } + fadeIn(tween(220))) togetherWith
                (slideOutHorizontally(tween(260)) { -it * dir / 4 } + fadeOut(tween(160)))
        },
        label = "nav",
    ) { screen -> content(screen) }
}

// ------------------------------------------------------------------ widgets

@Composable
fun AppTopBar(
    title: String,
    onBack: (() -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
) {
    Row(
        Modifier.fillMaxWidth().height(60.dp).padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (onBack != null) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Back") }
        } else {
            Spacer(Modifier.width(16.dp))
        }
        Text(
            title,
            style = MaterialTheme.typography.titleLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        actions()
    }
}

/** One UI style large title header used by the Samsung-flavoured apps. */
@Composable
fun LargeTitle(title: String, subtitle: String? = null) {
    Column(
        Modifier.fillMaxWidth().padding(top = 56.dp, bottom = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(title, fontSize = 34.sp, fontWeight = FontWeight.Normal)
        if (subtitle != null) {
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
fun Avatar(name: String?, color: Int, size: Dp = 44.dp, modifier: Modifier = Modifier) {
    val bg = if (color != 0) Color(color) else Color(0xFF8A9BA8)
    Box(
        modifier.size(size).clip(CircleShape).background(bg),
        contentAlignment = Alignment.Center,
    ) {
        val letter = name?.firstOrNull { it.isLetter() }?.uppercaseChar()
        if (letter != null) {
            Text(letter.toString(), color = Color.White, fontSize = (size.value * 0.42f).sp, fontWeight = FontWeight.Medium)
        } else {
            Icon(Icons.Filled.Person, null, tint = Color.White, modifier = Modifier.size(size * 0.6f))
        }
    }
}

@Composable
fun ListRow(
    title: String,
    subtitle: String? = null,
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
    bold: Boolean = false,
    onClick: (() -> Unit)? = null,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .let { if (onClick != null) it.clickable(onClick = onClick) else it }
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (leading != null) {
            leading()
            Spacer(Modifier.width(14.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(
                title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = if (bold) FontWeight.SemiBold else FontWeight.Normal,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            if (subtitle != null) {
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (bold) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = if (bold) FontWeight.Medium else FontWeight.Normal,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (trailing != null) {
            Spacer(Modifier.width(8.dp))
            trailing()
        }
    }
}

@Composable
fun SectionHeader(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 16.dp, top = 16.dp, bottom = 6.dp),
    )
}

@Composable
fun ThinDivider() = HorizontalDivider(
    Modifier.padding(start = 16.dp),
    thickness = 0.5.dp,
    color = MaterialTheme.colorScheme.outlineVariant,
)

// ------------------------------------------------------------------ time

object TimeFmt {
    fun is24(ctx: Context) = DateFormat.is24HourFormat(ctx)

    fun clock(ctx: Context, t: Long): String =
        SimpleDateFormat(if (is24(ctx)) "H:mm" else "h:mm a", Locale.getDefault()).format(Date(t))

    fun clockShort(ctx: Context, t: Long): String =
        SimpleDateFormat(if (is24(ctx)) "H:mm" else "h:mm", Locale.getDefault()).format(Date(t))

    /** Messaging-list style: 5:23 PM / Yesterday / Mon / Dec 3 / 12/3/24. */
    fun list(ctx: Context, t: Long): String {
        val now = Calendar.getInstance()
        val then = Calendar.getInstance().apply { timeInMillis = t }
        val sameYear = now.get(Calendar.YEAR) == then.get(Calendar.YEAR)
        val dayDiff = daysBetween(then, now)
        return when {
            dayDiff == 0 -> clock(ctx, t)
            dayDiff == 1 -> "Yesterday"
            dayDiff < 7 -> SimpleDateFormat("EEE", Locale.getDefault()).format(Date(t))
            sameYear -> SimpleDateFormat("MMM d", Locale.getDefault()).format(Date(t))
            else -> SimpleDateFormat("M/d/yy", Locale.getDefault()).format(Date(t))
        }
    }

    fun dayHeader(t: Long): String {
        val now = Calendar.getInstance()
        val then = Calendar.getInstance().apply { timeInMillis = t }
        return when (daysBetween(then, now)) {
            0 -> "Today"
            1 -> "Yesterday"
            else -> SimpleDateFormat(
                if (now.get(Calendar.YEAR) == then.get(Calendar.YEAR)) "EEEE, MMMM d" else "MMMM d, yyyy",
                Locale.getDefault(),
            ).format(Date(t))
        }
    }

    fun daysBetween(a: Calendar, b: Calendar): Int {
        val x = (a.clone() as Calendar).apply { set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0) }
        val y = (b.clone() as Calendar).apply { set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0) }
        return Math.round((y.timeInMillis - x.timeInMillis) / 86_400_000.0).toInt()
    }

    fun duration(sec: Int): String = if (sec >= 3600) "%d:%02d:%02d".format(sec / 3600, (sec / 60) % 60, sec % 60)
    else "%d:%02d".format(sec / 60, sec % 60)
}
