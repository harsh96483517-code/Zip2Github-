@file:OptIn(ExperimentalMaterial3Api::class)
package com.githubhub.pro.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.githubhub.pro.data.remote.CreateRepoReq

@Composable fun LoginScreen(vm: MainVm, modifier: Modifier = Modifier) {
    var token by remember { mutableStateOf("") }
    val ctx = LocalContext.current
    Column(modifier.fillMaxSize().padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Spacer(Modifier.height(40.dp))
        Text("GitHub Hub Pro", style = MaterialTheme.typography.headlineMedium)
        Text("Connect with a Personal Access Token. It is validated against the GitHub API and stored encrypted (Android Keystore). You only enter it once.", style = MaterialTheme.typography.bodyMedium)
        OutlinedTextField(token, { token = it }, label = { Text("Personal access token") }, singleLine = true, visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth())
        Button({ vm.addAccount(token) }, enabled = token.length > 10 && !vm.busy, modifier = Modifier.fillMaxWidth()) { Text(if (vm.busy) "Validating..." else "Connect") }
        HubCard {
            Title("Permissions needed")
            Text("Classic token: scopes repo, workflow (and delete_repo to delete repos).\nFine-grained token: Contents (read/write), Actions (read/write), Metadata (read), Administration (write, for creating/deleting repos).\nMissing permissions are reported with the exact action that failed.", style = MaterialTheme.typography.bodySmall)
            TextButton({ openUrl(ctx, "https://github.com/settings/tokens") }) { Text("Open GitHub token settings") }
        }
    }
}

@Composable fun HomeScreen(vm: MainVm, go: (Int, Int) -> Unit) {
    val reports by vm.dao.reports().collectAsState(emptyList())
    val uploads by vm.dao.uploads().collectAsState(emptyList())
    val acct = vm.accounts.firstOrNull { it.login == vm.active }
    var create by remember { mutableStateOf(false) }
    val ctx = LocalContext.current
    val privateCount = vm.repos.count { it.isPrivate }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            HubCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (!acct?.avatar.isNullOrEmpty()) AsyncImage(acct!!.avatar, null, Modifier.size(48.dp).clip(CircleShape))
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(acct?.name ?: vm.active ?: "", style = MaterialTheme.typography.titleMedium)
                        Text("@${vm.active}" + (acct?.email?.let { "  $it" } ?: ""), style = MaterialTheme.typography.bodySmall)
                    }
                    IconButtonRefresh { vm.refreshAccounts(); vm.loadRepos() }
                }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Chip("${vm.repos.size} repos", Info); Chip("$privateCount private", MaterialTheme.colorScheme.secondary); Chip("${vm.repos.size - privateCount} public", Ok)
                }
            }
        }
        item {
            val running = reports.count { it.status != "completed" } + vm.runs.count { it.status != "completed" }
            val failed = reports.count { it.conclusion == "failure" }
            val lastOk = reports.firstOrNull { it.conclusion == "success" }
            HubCard {
                Title("Builds")
                Text("Running now: ${vm.runs.count { it.status != "completed" }}   Failed (analysed): $failed")
                Text(lastOk?.let { "Latest success: ${it.repo} #${it.runNumber}" + if (it.artifactBytes > 0) " - artifacts ${fmtSize(it.artifactBytes)}" else "" } ?: "No successful build analysed yet.", style = MaterialTheme.typography.bodySmall)
            }
        }
        item {
            Title("Quick actions")
            val acts = listOf<Pair<String, () -> Unit>>(
                "Create Repository" to { create = true }, "Upload ZIP" to { go(2, 0) }, "Upload Folder" to { go(2, 1) },
                "Clone Repository" to { go(1, 0) }, "Create File" to { go(1, 0) }, "Build APK" to { go(3, 0) },
                "Build AAB" to { go(3, 6) }, "View Build Errors" to { go(3, 4) },
            )
            acts.chunked(2).forEach { row ->
                Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { (l, f) -> FilledTonalButton(f, Modifier.weight(1f)) { Text(l, maxLines = 1) } }
                }
            }
        }
        item { Title("Recent uploads") }
        if (uploads.isEmpty()) item { Text("No uploads yet.", style = MaterialTheme.typography.bodySmall) }
        items(uploads.take(5)) { u -> HubCard { Text("${u.repo} @ ${u.branch}"); Mono("${u.commitSha.take(7)}  ${u.fileCount} files  ${u.message}") } }
        item { Title("Recent builds") }
        if (reports.isEmpty()) item { Text("No analysed builds yet. Open Builds > History and tap Analyze on a run.", style = MaterialTheme.typography.bodySmall) }
        items(reports.take(6)) { r ->
            HubCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("${r.repo} #${r.runNumber}", Modifier.weight(1f)); Chip(statusLabel(r.status, r.conclusion), statusColor(r.status, r.conclusion))
                }
                Mono("${r.sha.take(7)}  ${r.branch}  ${r.durationSec}s  errors ${r.errors}  warnings ${r.warnings}")
                r.rootTitle?.let { Text("Root cause: $it", style = MaterialTheme.typography.bodySmall) }
            }
        }
    }
    if (create) CreateRepoDialog(vm, onDone = { create = false; go(2, 0) }, onDismiss = { create = false })
}

@Composable fun IconButtonRefresh(onClick: () -> Unit) = IconButton(onClick) { Icon(Icons.Filled.Refresh, "Refresh") }

@Composable fun CreateRepoDialog(vm: MainVm, onDone: () -> Unit, onDismiss: () -> Unit) {
    var name by remember { mutableStateOf("") }; var desc by remember { mutableStateOf("") }
    var priv by remember { mutableStateOf(true) }; var readme by remember { mutableStateOf(true) }
    var ignore by remember { mutableStateOf("None") }; var lic by remember { mutableStateOf("None") }
    val ctx = LocalContext.current
    AlertDialog(onDismissRequest = onDismiss, title = { Text("Create repository") }, text = {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            OutlinedTextField(name, { name = it.trim() }, label = { Text("Name") }, singleLine = true)
            OutlinedTextField(desc, { desc = it }, label = { Text("Description") })
            Row(verticalAlignment = Alignment.CenterVertically) { Switch(priv, { priv = it }); Spacer(Modifier.width(8.dp)); Text(if (priv) "Private" else "Public") }
            Row(verticalAlignment = Alignment.CenterVertically) { Switch(readme, { readme = it }); Spacer(Modifier.width(8.dp)); Text("Initialize README (default branch main)") }
            Picker(".gitignore", ignore, listOf("None", "Android", "Java", "Kotlin", "Node", "Python"), { ignore = it })
            Picker("License", lic, listOf("None", "mit", "apache-2.0", "gpl-3.0", "unlicense"), { lic = it })
        }
    }, confirmButton = {
        TextButton({
            vm.createRepo(CreateRepoReq(name, desc, priv, readme, ignore.takeIf { it != "None" }, lic.takeIf { it != "None" })) { r ->
                copyText(ctx, r.htmlUrl); vm.say("Created ${r.fullName}. URL copied."); onDone()
            }
        }, enabled = name.isNotBlank() && !vm.busy) { Text("Create") }
    }, dismissButton = { TextButton(onDismiss) { Text("Cancel") } })
}

@Composable fun SettingsScreen(vm: MainVm) {
    val patches by vm.dao.patches().collectAsState(emptyList())
    var token by remember { mutableStateOf("") }; var confirmClear by remember { mutableStateOf(false) }
    var removing by remember { mutableStateOf<String?>(null) }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item { Title("Accounts") }
        items(vm.accounts) { a ->
            HubCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (a.avatar.isNotEmpty()) AsyncImage(a.avatar, null, Modifier.size(36.dp).clip(CircleShape))
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) { Text(a.login); Text("${a.pub} public / ${a.priv} private repos", style = MaterialTheme.typography.bodySmall) }
                    if (a.login == vm.active) Chip("Active", Ok)
                }
                Text(a.error ?: ("Permissions: " + (a.scopes?.ifBlank { "none listed" } ?: "fine-grained token (set per repository; GitHub does not list them)")), style = MaterialTheme.typography.bodySmall)
                Row { if (a.login != vm.active) TextButton({ vm.switchAccount(a.login) }) { Text("Switch") }; TextButton({ vm.refreshAccounts() }) { Text("Refresh") }; TextButton({ removing = a.login }) { Text("Remove") } }
            }
        }
        item {
            HubCard {
                Title("Add account")
                OutlinedTextField(token, { token = it }, label = { Text("Personal access token") }, singleLine = true, visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth())
                Button({ vm.addAccount(token); token = "" }, enabled = token.length > 10) { Text("Validate & add") }
            }
        }
        item { Title("Applied fixes (rollback available)") }
        if (patches.isEmpty()) item { Text("None.", style = MaterialTheme.typography.bodySmall) }
        items(patches) { p ->
            HubCard {
                Text("${p.repo}: ${p.path}${if (p.rolledBack) "  (rolled back)" else ""}"); Text(p.explanation, style = MaterialTheme.typography.bodySmall)
                if (!p.rolledBack) TextButton({ vm.rollback(p) }) { Text("Rollback") }
            }
        }
        item {
            HubCard {
                Title("Local data")
                Text("Reports, upload history and patch history are stored on this device. Tokens are never included in exports.", style = MaterialTheme.typography.bodySmall)
                OutlinedButton({ confirmClear = true }) { Text("Clear local history") }
            }
        }
    }
    if (confirmClear) Confirm("Clear history?", "Deletes reports, upload and patch history on this device.", { vm.clearHistory(); confirmClear = false }, { confirmClear = false })
    removing?.let { l -> Confirm("Remove $l?", "The stored token will be deleted from this device.", { vm.removeAccount(l); removing = null }, { removing = null }) }
}
