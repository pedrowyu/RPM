package com.pedrowyu.rpm.ui

import androidx.compose.material.icons.rounded.KeyboardArrowDown

import androidx.compose.ui.graphics.graphicsLayer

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

/** Painel de vidro: véu translúcido sobre base escura, com borda que brilha no topo. */
fun Modifier.glass(radius: Dp = 24.dp): Modifier = this
    .clip(RoundedCornerShape(radius))
    .background(RpmColors.BgElev.copy(alpha = 0.55f))
    .background(RpmColors.Glass)
    .border(1.dp, RpmColors.GlassBorder, RoundedCornerShape(radius))

/** Fundo preto com brilho dourado no topo e brasa discreta embaixo. */
fun Modifier.glowBackground(): Modifier = drawBehind {
    val r1 = size.width * 1.1f
    val c1 = Offset(size.width * 0.18f, size.height * 0.05f)
    drawCircle(Brush.radialGradient(listOf(RpmColors.Gold.copy(alpha = 0.16f), Color.Transparent), c1, r1), r1, c1)
    val r2 = size.width * 0.9f
    val c2 = Offset(size.width * 0.9f, size.height * 0.92f)
    drawCircle(Brush.radialGradient(listOf(RpmColors.Ember.copy(alpha = 0.10f), Color.Transparent), c2, r2), r2, c2)
}

@Composable
fun BrandLogo(size: Dp, modifier: Modifier = Modifier) {
    androidx.compose.foundation.Image(
        painter = androidx.compose.ui.res.painterResource(com.pedrowyu.rpm.R.drawable.logo),
        contentDescription = "RPM",
        modifier = modifier.size(size).clip(RoundedCornerShape(size * 0.24f)),
    )
}

@Composable
fun GradientButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true,
) {
    val shape = RoundedCornerShape(16.dp)
    val content = if (enabled) RpmColors.OnGold else RpmColors.Muted
    Box(
        modifier
            .clip(shape)
            .background(if (enabled) RpmColors.Brand else SolidColor(RpmColors.GlassStrong))
            .then(if (enabled) Modifier.border(1.dp, RpmColors.GoldBright.copy(alpha = 0.5f), shape) else Modifier)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(vertical = 16.dp, horizontal = 20.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (icon != null) {
                Icon(icon, null, tint = content, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
            }
            Text(text, color = content, fontWeight = FontWeight.Bold, fontSize = 16.sp)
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
            .glass(16.dp)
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
            .glass(24.dp)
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
            focusedBorderColor = RpmColors.Gold,
            unfocusedBorderColor = RpmColors.Outline,
            focusedContainerColor = RpmColors.GlassStrong,
            unfocusedContainerColor = RpmColors.GlassStrong,
            focusedLabelColor = RpmColors.Gold,
            unfocusedLabelColor = RpmColors.Muted,
            cursorColor = RpmColors.Gold,
        ),
    )
}

@Composable
fun Avatar(url: String?, size: Dp, modifier: Modifier = Modifier, dotColor: Color? = null, ringColor: Color = RpmColors.Bg) {
    Box(modifier.size(size)) {
        Box(
            Modifier.fillMaxSize().clip(CircleShape).background(RpmColors.GlassStrong),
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

/**
 * Imita o card de perfil do Discord com a atividade, com o tempo correndo ao vivo.
 * [inicio]/[fim] (ms) mostram decorrido, restante ou barra de progresso como no Discord.
 */
@Composable
fun ActivityPreviewCard(
    user: DiscordUser?,
    type: Int,
    name: String,
    details: String,
    state: String,
    showTime: Boolean,
    cabecalho: String? = null,
    imagem: String? = null,
    inicio: Long? = null,
    fim: Long? = null,
    botoes: List<String> = emptyList(),
) {
    val aberto = remember { System.currentTimeMillis() }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(showTime) {
        while (showTime) {
            now = System.currentTimeMillis()
            delay(1_000)
        }
    }
    val ini = if (showTime) (inicio ?: if (fim == null) aberto else null) else null
    val fimEf = if (showTime) fim else null

    Column(Modifier.fillMaxWidth().glass(24.dp)) {
        Box(Modifier.fillMaxWidth().height(96.dp)) {
            Box(Modifier.fillMaxWidth().height(60.dp).background(RpmColors.Brand))
            Box(
                Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = 14.dp)
                    .size(76.dp)
                    .background(RpmColors.BgElev, CircleShape)
                    .padding(4.dp),
            ) {
                Avatar(url = user?.avatarUrl, size = 68.dp, dotColor = RpmColors.Online, ringColor = RpmColors.BgElev)
            }
        }
        Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 16.dp)) {
            Text(user?.displayName ?: "Você", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            if (user != null) Text("@${user.username}", style = MaterialTheme.typography.bodySmall, color = RpmColors.Muted)
            Spacer(Modifier.height(14.dp))
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(RpmColors.GlassStrong).padding(14.dp),
            ) {
                Text(
                    cabecalho ?: TYPE_HEADER[type] ?: "JOGANDO",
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
                        if (imagem != null) {
                            coil.compose.AsyncImage(
                                model = imagem, contentDescription = null,
                                modifier = Modifier.fillMaxSize(),
                                contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                            )
                        } else {
                            Text(
                                name.trim().firstOrNull()?.uppercase() ?: "R",
                                color = RpmColors.OnGold,
                                fontWeight = FontWeight.Black,
                                fontSize = 26.sp,
                            )
                        }
                    }
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text(name.ifBlank { "App" }, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (details.isNotBlank()) PreviewLine(details)
                        if (state.isNotBlank()) PreviewLine(state)
                        when {
                            ini != null && fimEf == null -> TempoVerde("${elapsed(now - ini)} decorrido")
                            ini == null && fimEf != null -> TempoVerde("${elapsed((fimEf - now).coerceAtLeast(0))} restante")
                            else -> {}
                        }
                    }
                }
                if (ini != null && fimEf != null) {
                    val total = (fimEf - ini).coerceAtLeast(1)
                    val pos = (now - ini).coerceIn(0, total)
                    Spacer(Modifier.height(12.dp))
                    Box(Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(4.dp)).background(RpmColors.Outline)) {
                        Box(Modifier.fillMaxWidth(pos.toFloat() / total).fillMaxHeight().background(RpmColors.Text))
                    }
                    Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(elapsed(pos), style = MaterialTheme.typography.labelSmall, color = RpmColors.Muted)
                        Text(elapsed(total), style = MaterialTheme.typography.labelSmall, color = RpmColors.Muted)
                    }
                }
                botoes.forEach { b ->
                    Spacer(Modifier.height(8.dp))
                    Box(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(RpmColors.Outline).padding(vertical = 9.dp),
                        contentAlignment = Alignment.Center,
                    ) { Text(b, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodySmall) }
                }
            }
        }
    }
}

@Composable
private fun TempoVerde(t: String) {
    Text(t, style = MaterialTheme.typography.bodySmall, color = RpmColors.Online, fontWeight = FontWeight.SemiBold)
}

/**
 * Seção que abre e fecha: uma cápsula com o nome, um resumo do que está escolhido
 * e a seta. O conteúdo aparece embaixo quando aberta.
 */
@Composable
fun Expansivel(
    titulo: String,
    resumo: String?,
    aberto: Boolean,
    onToggle: () -> Unit,
    icone: androidx.compose.ui.graphics.vector.ImageVector? = null,
    conteudo: @Composable ColumnScope.() -> Unit,
) {
    val giro by androidx.compose.animation.core.animateFloatAsState(if (aberto) 180f else 0f, label = "seta")
    Column(Modifier.fillMaxWidth().glass(22.dp)) {
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).clickable(onClick = onToggle)
                .padding(horizontal = 18.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (icone != null) {
                Box(
                    Modifier.size(34.dp).clip(RoundedCornerShape(11.dp)).background(RpmColors.Gold.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center,
                ) { Icon(icone, null, tint = RpmColors.Gold, modifier = Modifier.size(19.dp)) }
                Spacer(Modifier.width(12.dp))
            }
            Column(Modifier.weight(1f)) {
                Text(titulo, fontWeight = FontWeight.SemiBold)
                if (!resumo.isNullOrBlank() && !aberto) {
                    Text(resumo, style = MaterialTheme.typography.bodySmall, color = RpmColors.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            Icon(
                androidx.compose.material.icons.Icons.Rounded.KeyboardArrowDown, null,
                tint = RpmColors.Muted, modifier = Modifier.graphicsLayer { rotationZ = giro },
            )
        }
        androidx.compose.animation.AnimatedVisibility(aberto) {
            Column(
                Modifier.fillMaxWidth().padding(start = 18.dp, end = 18.dp, bottom = 18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                content = conteudo,
            )
        }
    }
}

/** Opção de lista com marcação e, à direita, uma prévia pequena do que ela faz. */
@Composable
fun OpcaoComPrevia(
    texto: String,
    selecionada: Boolean,
    onClick: () -> Unit,
    previa: (@Composable () -> Unit)? = null,
) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
            .background(if (selecionada) RpmColors.Gold.copy(alpha = 0.12f) else androidx.compose.ui.graphics.Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(18.dp).clip(CircleShape)
                .background(if (selecionada) RpmColors.Gold else RpmColors.Outline),
            contentAlignment = Alignment.Center,
        ) { if (selecionada) Box(Modifier.size(7.dp).clip(CircleShape).background(RpmColors.OnGold)) }
        Spacer(Modifier.width(12.dp))
        Text(
            texto, Modifier.weight(1f),
            color = if (selecionada) RpmColors.Gold else RpmColors.Text,
            fontWeight = if (selecionada) FontWeight.SemiBold else FontWeight.Normal,
            style = MaterialTheme.typography.bodyMedium,
        )
        if (previa != null) {
            Spacer(Modifier.width(8.dp))
            previa()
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
