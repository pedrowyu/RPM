package com.pedrowyu.rpm.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.pedrowyu.rpm.data.DiscordUser
import com.pedrowyu.rpm.ui.theme.RpmColors
import kotlinx.coroutines.delay

/** Fundo escuro com dois brilhos suaves (violeta em cima, ciano embaixo). */
fun Modifier.glowBackground(): Modifier = drawBehind {
    val r1 = size.width * 0.95f
    val c1 = Offset(size.width * 0.15f, size.height * 0.12f)
    drawCircle(Brush.radialGradient(listOf(RpmColors.Violet.copy(alpha = 0.30f), Color.Transparent), c1, r1), r1, c1)
    val r2 = size.width * 0.8f
    val c2 = Offset(size.width * 0.95f, size.height * 0.85f)
    drawCircle(Brush.radialGradient(listOf(RpmColors.Cyan.copy(alpha = 0.16f), Color.Transparent), c2, r2), r2, c2)
}

@Composable
fun BrandLogo(size: Dp, modifier: Modifier = Modifier) {
    Box(
        modifier.size(size).clip(RoundedCornerShape(size * 0.3f)).background(RpmColors.Brand),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier.size(size * 0.62f).border(size * 0.045f, Color.White, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Rounded.PlayArrow, null, tint = Color.White, modifier = Modifier.size(size * 0.42f))
        }
    }
}

@Composable
fun GradientButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true,
) {
    Box(
        modifier
            .clip(RoundedCornerShape(18.dp))
            .background(if (enabled) RpmColors.Brand else SolidColor(RpmColors.Outline))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(vertical = 16.dp, horizontal = 20.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (icon != null) {
                Icon(icon, null, tint = Color.White, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
            }
            Text(text, color = if (enabled) Color.White else RpmColors.Muted, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
        }
    }
}

@Composable
fun GhostButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    color: Color = RpmColors.Text,
) {
    Box(
        modifier
            .clip(RoundedCornerShape(18.dp))
            .background(RpmColors.SurfaceHigh)
            .border(1.dp, RpmColors.Outline, RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 16.dp, horizontal = 20.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (icon != null) {
                Icon(icon, null, tint = color, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
            }
            Text(text, color = color, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
        }
    }
}

@Composable
fun TopBar(title: String, onBack: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onBack) {
            Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Voltar", tint = RpmColors.Text)
        }
        Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
    }
}

@Composable
fun SectionCard(title: String, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(RpmColors.Surface)
            .border(1.dp, RpmColors.Outline, RoundedCornerShape(24.dp))
            .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        content()
    }
}

@Composable
fun SectionLabel(text: String) {
    Text(
        text.uppercase(),
        style = MaterialTheme.typography.labelMedium,
        color = RpmColors.Muted,
        fontWeight = FontWeight.Bold,
        letterSpacing = 1.2.sp,
    )
}

@Composable
fun RpmTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    trailing: (@Composable () -> Unit)? = null,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        singleLine = true,
        shape = RoundedCornerShape(14.dp),
        visualTransformation = visualTransformation,
        trailingIcon = trailing,
        modifier = modifier.fillMaxWidth(),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = RpmColors.Violet,
            unfocusedBorderColor = RpmColors.Outline,
            focusedContainerColor = RpmColors.SurfaceHigh,
            unfocusedContainerColor = RpmColors.SurfaceHigh,
            focusedLabelColor = RpmColors.Violet,
            unfocusedLabelColor = RpmColors.Muted,
            cursorColor = RpmColors.Violet,
        ),
    )
}

@Composable
fun Avatar(url: String?, size: Dp, modifier: Modifier = Modifier, dotColor: Color? = null, ringColor: Color = RpmColors.Bg) {
    Box(modifier.size(size)) {
        Box(
            Modifier.fillMaxSize().clip(CircleShape).background(RpmColors.SurfaceHigh),
            contentAlignment = Alignment.Center,
        ) {
            if (url == null) {
                Icon(Icons.Rounded.Person, null, tint = RpmColors.Muted, modifier = Modifier.size(size * 0.55f))
            } else {
                AsyncImage(url, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            }
        }
        if (dotColor != null) {
            Box(
                Modifier
                    .align(Alignment.BottomEnd)
                    .size(size * 0.32f)
                    .clip(CircleShape)
                    .background(ringColor)
                    .padding(size * 0.06f)
                    .clip(CircleShape)
                    .background(dotColor)
            )
        }
    }
}

@Composable
fun StatusPill(text: String, color: Color) {
    Row(
        Modifier
            .clip(RoundedCornerShape(50))
            .background(color.copy(alpha = 0.12f))
            .padding(horizontal = 12.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(8.dp).clip(CircleShape).background(color))
        Spacer(Modifier.width(8.dp))
        Text(text, color = color, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
fun WarningCard(text: String) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(RpmColors.Idle.copy(alpha = 0.08f))
            .border(1.dp, RpmColors.Idle.copy(alpha = 0.25f), RoundedCornerShape(16.dp))
            .padding(14.dp),
    ) {
        Icon(Icons.Rounded.Warning, null, tint = RpmColors.Idle, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(10.dp))
        Text(text, style = MaterialTheme.typography.bodySmall, color = RpmColors.Text.copy(alpha = 0.85f))
    }
}

private val TYPE_HEADER = mapOf(0 to "JOGANDO", 2 to "OUVINDO", 3 to "ASSISTINDO", 5 to "COMPETINDO EM")

/** Imita o card de perfil do Discord com a atividade, com o tempo correndo ao vivo. */
@Composable
fun ActivityPreviewCard(
    user: DiscordUser?,
    type: Int,
    name: String,
    details: String,
    state: String,
    showTime: Boolean,
) {
    val start = remember { System.currentTimeMillis() }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(showTime) {
        while (showTime) {
            now = System.currentTimeMillis()
            delay(1_000)
        }
    }
    val shape = RoundedCornerShape(24.dp)

    Column(
        Modifier.fillMaxWidth().clip(shape).background(RpmColors.Surface).border(1.dp, RpmColors.Outline, shape),
    ) {
        Box(Modifier.fillMaxWidth().height(96.dp)) {
            Box(Modifier.fillMaxWidth().height(60.dp).background(RpmColors.Brand))
            Box(
                Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = 14.dp)
                    .size(76.dp)
                    .background(RpmColors.Surface, CircleShape)
                    .padding(4.dp),
            ) {
                Avatar(url = user?.avatarUrl, size = 68.dp, dotColor = RpmColors.Online, ringColor = RpmColors.Surface)
            }
        }
        Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 16.dp)) {
            Text(user?.displayName ?: "Você", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            if (user != null) Text("@${user.username}", style = MaterialTheme.typography.bodySmall, color = RpmColors.Muted)
            Spacer(Modifier.height(14.dp))
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(RpmColors.SurfaceHigh).padding(14.dp),
            ) {
                Text(
                    TYPE_HEADER[type] ?: "JOGANDO",
                    style = MaterialTheme.typography.labelSmall,
                    color = RpmColors.Muted,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp,
                )
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier.size(64.dp).clip(RoundedCornerShape(14.dp)).background(RpmColors.Brand),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            name.trim().firstOrNull()?.uppercase() ?: "R",
                            color = Color.White,
                            fontWeight = FontWeight.Black,
                            fontSize = 26.sp,
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text(name.ifBlank { "App" }, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (details.isNotBlank()) PreviewLine(details)
                        if (state.isNotBlank()) PreviewLine(state)
                        if (showTime) {
                            Text(
                                "${elapsed(now - start)} decorrido",
                                style = MaterialTheme.typography.bodySmall,
                                color = RpmColors.Online,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PreviewLine(text: String) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = RpmColors.Text.copy(alpha = 0.8f), maxLines = 1, overflow = TextOverflow.Ellipsis)
}

private fun elapsed(ms: Long): String {
    val s = (ms / 1000).coerceAtLeast(0)
    val h = s / 3600
    val m = (s % 3600) / 60
    val sec = s % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, sec) else "%02d:%02d".format(m, sec)
}
