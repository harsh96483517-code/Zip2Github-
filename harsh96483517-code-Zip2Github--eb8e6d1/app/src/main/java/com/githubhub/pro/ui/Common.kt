package com.githubhub.pro.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import com.githubhub.pro.domain.Severity
import java.io.File

@Composable fun HubCard(modifier: Modifier = Modifier, onClick: (() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    val colors = CardDefaults.outlinedCardColors(containerColor = MaterialTheme.colorScheme.surface)
    val border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    if (onClick != null) OutlinedCard(onClick, modifier, shape = RoundedCornerShape(10.dp), colors = colors, border = border) { Column(Modifier.padding(12.dp), content = content) }
    else OutlinedCard(modifier, shape = RoundedCornerShape(10.dp), colors = colors, border = border) { Column(Modifier.padding(12.dp), content = content) }
}
@Composable fun Title(t: String) = Text(t, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(vertical = 6.dp))
@Composable fun Mono(t: String, modifier: Modifier = Modifier, color: Color = Color.Unspecified) = Text(t, modifier, color = color, fontFamily = FontFamily.Monospace, fontSize = 11.sp, lineHeight = 14.sp)

fun statusColor(status: String?, conclusion: String?): Color = when {
    status == "in_progress" -> Info
    status == "queued" || status == "waiting" || status == "pending" || status == "requested" -> Warn
    conclusion == "success" -> Ok
    conclusion == "failure" || conclusion == "timed_out" -> Bad
    conclusion == "cancelled" || conclusion == "skipped" -> Color(0xFF8B949E)
    conclusion == "action_required" -> Warn
    else -> Color(0xFF8B949E)
}
fun statusLabel(status: String?, conclusion: String?): String =
    if (status == "completed") (conclusion ?: "completed").replace('_', ' ').replaceFirstChar { it.uppercase() }
    else (status ?: "unknown").replace('_', ' ').replaceFirstChar { it.uppercase() }
fun sevColor(s: Severity): Color = when (s) { Severity.CRITICAL, Severity.HIGH -> Bad; Severity.MEDIUM -> Warn; Severity.LOW -> Info; Severity.WARNING -> Warn; Severity.INFO -> Color(0xFF8B949E) }

@Composable fun Chip(text: String, color: Color) = Surface(color = color.copy(alpha = 0.18f), shape = RoundedCornerShape(6.dp), border = BorderStroke(1.dp, color.copy(alpha = 0.6f))) {
    Text(text, Modifier.padding(horizontal = 8.dp, vertical = 2.dp), color = color, style = MaterialTheme.typography.labelSmall)
}

@Composable fun Picker(label: String, value: String, options: List<String>, onPick: (String) -> Unit, modifier: Modifier = Modifier) {
    var open by remember { mutableStateOf(false) }
    Box(modifier) {
        OutlinedButton({ open = true }, Modifier.fillMaxWidth()) { Text("$label: $value", maxLines = 1) }
        DropdownMenu(open, { open = false }) { options.forEach { o -> DropdownMenuItem(text = { Text(o) }, onClick = { open = false; onPick(o) }) } }
    }
}
@Composable fun Confirm(title: String, text: String, onYes: () -> Unit, onNo: () -> Unit) = AlertDialog(
    onDismissRequest = onNo, title = { Text(title) }, text = { Text(text) },
    confirmButton = { TextButton(onYes) { Text("Confirm") } }, dismissButton = { TextButton(onNo) { Text("Cancel") } })

fun fmtSize(b: Long): String = when { b >= 1 shl 20 -> "%.1f MB".format(b / 1048576.0); b >= 1024 -> "%.1f KB".format(b / 1024.0); else -> "$b B" }
fun openUrl(c: Context, url: String) = c.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
fun copyText(c: Context, text: String) { (c.getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager).setPrimaryClip(android.content.ClipData.newPlainText("hub", text)) }
fun fileUri(c: Context, f: File): Uri = FileProvider.getUriForFile(c, "${c.packageName}.files", f)
fun shareFile(c: Context, f: File) = c.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("application/octet-stream").putExtra(Intent.EXTRA_STREAM, fileUri(c, f)).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), "Share").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
fun installApk(c: Context, f: File) {
    if (!c.packageManager.canRequestPackageInstalls()) {
        c.startActivity(Intent(android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${c.packageName}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); return
    }
    c.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(fileUri(c, f), "application/vnd.android.package-archive").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK))
}
