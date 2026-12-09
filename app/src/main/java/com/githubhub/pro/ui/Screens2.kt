@file:OptIn(ExperimentalMaterial3Api::class)
package com.githubhub.pro.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.githubhub.pro.data.remote.*
import com.githubhub.pro.domain.Diff

@Composable fun ReposScreen(vm: MainVm, open: Boolean, setOpen: (Boolean) -> Unit) {
    if (open && vm.sel != null) { RepoDetail(vm) { setOpen(false) }; return }
    var q by remember { mutableStateOf("") }; var sort by remember { mutableStateOf("Recently updated") }; var create by remember { mutableStateOf(false) }
    val list = vm.repos.filter { it.name.contains(q, true) || (it.description ?: "").contains(q, true) }.let {
        when (sort) { "Name" -> it.sortedBy { r -> r.name.lowercase() }; "Private first" -> it.sortedByDescending { r -> r.isPrivate }; else -> it.sortedByDescending { r -> r.updatedAt } }
    }
    Column(Modifier.fillMaxSize().padding(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(q, { q = it }, Modifier.weight(1f), placeholder = { Text("Search repositories") }, singleLine = true, leadingIcon = { Icon(Icons.Filled.Search, null) })
            IconButton({ create = true }) { Icon(Icons.Filled.Add, "Create") }
            IconButtonRefresh { vm.loadRepos() }
        }
        Picker("Sort", sort, listOf("Recently updated", "Name", "Private first"), { sort = it })
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(vertical = 8.dp)) {
            items(list, key = { it.id }) { r ->
                HubCard(onClick = { vm.select(r); setOpen(true) }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(r.fullName, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
                        Chip(if (r.isPrivate) "Private" else "Public", if (r.isPrivate) MaterialTheme.colorScheme.secondary else Ok)
                        if (r.archived) { Spacer(Modifier.width(4.dp)); Chip("Archived", Warn) }
                    }
                    r.description?.let { Text(it, style = MaterialTheme.typography.bodySmall, maxLines = 2) }
                }
            }
        }
    }
    if (create) CreateRepoDialog(vm, onDone = { create = false; setOpen(true) }, onDismiss = { create = false })
}

@Composable fun RepoDetail(vm: MainVm, close: () -> Unit) {
    val r = vm.sel ?: return
    var tab by remember { mutableIntStateOf(0) }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(close) { Icon(Icons.Filled.ArrowBack, "Back") }
            Column(Modifier.weight(1f)) { Text(r.fullName, style = MaterialTheme.typography.titleMedium) }
        }
        Picker("Branch", vm.branch, vm.branches.map { it.name }, { vm.setBranch(it) }, Modifier.padding(horizontal = 12.dp))
        ScrollableTabRow(tab, edgePadding = 8.dp) { listOf("Files", "Branches", "Commits", "Settings").forEachIndexed { i, t -> Tab(tab == i, { tab = i; if (i == 2) vm.loadCommits() }, text = { Text(t) }) } }
        when (tab) { 0 -> FilesTab(vm); 1 -> BranchesTab(vm); 2 -> CommitsTab(vm); else -> RepoSettingsTab(vm, close) }
    }
}

@Composable fun FilesTab(vm: MainVm) {
    val ctx = LocalContext.current
    val of = vm.openFile
    var newName by remember { mutableStateOf<String?>(null) }; var newText by remember { mutableStateOf("") }
    var del by remember { mutableStateOf<ContentItem?>(null) }; var ren by remember { mutableStateOf<ContentItem?>(null) }; var renText by remember { mutableStateOf("") }
    var dlItem by remember { mutableStateOf<ContentItem?>(null) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { u -> u?.let { vm.uploadSingle(it) } }
    val saver = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("*/*")) { u -> u?.let { dlItem?.let { i -> vm.downloadFile(i, it) } } }
    val zipSaver = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { u -> u?.let { vm.downloadRepoZip(it) } }
    LaunchedEffect(vm.sel?.id) { if (vm.items.isEmpty()) vm.browse("") }
    if (of != null) {
        var text by remember(of.first) { mutableStateOf(of.second) }; var msg by remember(of.first) { mutableStateOf("Update ${of.first}") }
        Column(Modifier.padding(12.dp).fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(of.first, style = MaterialTheme.typography.titleSmall)
            OutlinedTextField(text, { text = it }, Modifier.weight(1f).fillMaxWidth())
            OutlinedTextField(msg, { msg = it }, label = { Text("Commit message") }, modifier = Modifier.fillMaxWidth())
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Button({ vm.saveFile(text, msg) }, enabled = text != of.second) { Text("Commit") }; OutlinedButton({ vm.openFile = null }) { Text("Close") } }
        }
        return
    }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FilledTonalButton({ newName = "" }) { Text("New file") }
                FilledTonalButton({ picker.launch(arrayOf("*/*")) }) { Text("Upload") }
                FilledTonalButton({ zipSaver.launch("${vm.sel?.name}-${vm.branch}.zip") }) { Text("ZIP") }
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                if (vm.path.isNotEmpty()) TextButton({ vm.browse(vm.path.substringBeforeLast('/', "")) }) { Text("..") }
                Text("/${vm.path}", style = MaterialTheme.typography.labelMedium)
            }
            TextButton({ vm.cloneSnapshot() }) { Text("Download local snapshot copy") }
            vm.localCopy?.let { Text("Saved to $it", style = MaterialTheme.typography.bodySmall) }
        }
        items(vm.items, key = { it.sha + it.path }) { i ->
            var menu by remember { mutableStateOf(false) }
            HubCard(onClick = { vm.open(i) }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(if (i.type == "dir") Icons.Filled.Folder else Icons.Filled.Description, null); Spacer(Modifier.width(8.dp))
                    Text(i.name, Modifier.weight(1f)); if (i.type != "dir") Text(fmtSize(i.size), style = MaterialTheme.typography.labelSmall)
                    if (i.type != "dir") Box {
                        IconButton({ menu = true }) { Icon(Icons.Filled.MoreVert, null) }
                        DropdownMenu(menu, { menu = false }) {
                            DropdownMenuItem({ Text("Download") }, { menu = false; dlItem = i; saver.launch(i.name) })
                            DropdownMenuItem({ Text("Rename") }, { menu = false; ren = i; renText = i.name })
                            DropdownMenuItem({ Text("Delete") }, { menu = false; del = i })
                        }
                    }
                }
            }
        }
    }
    newName?.let { n ->
        AlertDialog({ newName = null }, title = { Text("New file") }, text = { Column { OutlinedTextField(n, { newName = it }, label = { Text("File name") }); OutlinedTextField(newText, { newText = it }, label = { Text("Content") }) } },
            confirmButton = { TextButton({ vm.newFile(n, newText); newName = null; newText = "" }, enabled = n.isNotBlank()) { Text("Commit") } }, dismissButton = { TextButton({ newName = null }) { Text("Cancel") } })
    }
    del?.let { Confirm("Delete ${it.path}?", "Creates a commit on ${vm.branch} that removes the file.", { vm.deleteItem(it); del = null }, { del = null }) }
    ren?.let { i -> AlertDialog({ ren = null }, title = { Text("Rename") }, text = { OutlinedTextField(renText, { renText = it }) },
        confirmButton = { TextButton({ vm.rename(i, renText); ren = null }) { Text("Rename") } }, dismissButton = { TextButton({ ren = null }) { Text("Cancel") } }) }
}

@Composable fun BranchesTab(vm: MainVm) {
    var name by remember { mutableStateOf("") }; var cmpBase by remember { mutableStateOf("") }; var cmpHead by remember { mutableStateOf("") }; var del by remember { mutableStateOf<String?>(null) }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) { OutlinedTextField(name, { name = it.trim() }, Modifier.weight(1f), label = { Text("New branch from ${vm.branch}") }, singleLine = true); Button({ vm.createBranch(name); name = "" }, enabled = name.isNotBlank()) { Text("Create") } }
            Title("Compare")
            val names = vm.branches.map { it.name }
            Picker("Base", cmpBase.ifEmpty { "select" }, names, { cmpBase = it }); Picker("Head", cmpHead.ifEmpty { "select" }, names, { cmpHead = it })
            Button({ vm.compare(cmpBase, cmpHead) }, enabled = cmpBase.isNotEmpty() && cmpHead.isNotEmpty()) { Text("Compare") }
            vm.compareRes?.let { c -> Text("${c.status}: ahead ${c.aheadBy}, behind ${c.behindBy}, ${c.totalCommits} commits, ${c.files.size} files changed") }
        }
        items(vm.branches) { b ->
            HubCard { Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) { Text(b.name + if (b.name == vm.sel?.defaultBranch) "  (default)" else ""); Mono(b.commit.sha.take(7)) }
                if (b.name != vm.branch) TextButton({ vm.setBranch(b.name) }) { Text("Switch") }
                if (b.name != vm.sel?.defaultBranch) TextButton({ del = b.name }) { Text("Delete") }
            } }
        }
    }
    del?.let { Confirm("Delete branch $it?", "This removes the branch on GitHub.", { vm.deleteBranch(it); del = null }, { del = null }) }
}

@Composable fun CommitsTab(vm: MainVm) {
    val ctx = LocalContext.current
    val d = vm.commitDetail
    if (d != null) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            item {
                Text(d.commit.message); Mono(d.sha)
                Row { TextButton({ copyText(ctx, d.sha) }) { Text("Copy SHA") }; TextButton({ openUrl(ctx, d.htmlUrl) }) { Text("Open") }; TextButton({ vm.commitDetail = null }) { Text("Back") } }
            }
            items(d.files) { f ->
                HubCard { Text("${f.status}  ${f.filename}  +${f.additions} -${f.deletions}", style = MaterialTheme.typography.labelLarge)
                    f.patch?.take(4000)?.let { p -> p.lines().forEach { l -> Mono(l, color = if (l.startsWith("+")) Ok else if (l.startsWith("-")) Bad else androidx.compose.ui.graphics.Color.Unspecified) } } }
            }
        }
        return
    }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        items(vm.commits) { c -> HubCard(onClick = { vm.showCommit(c.sha) }) { Text(c.commit.message.lines().first(), maxLines = 2); Mono("${c.sha.take(7)}  ${c.commit.author?.name}  ${c.commit.author?.date}") } }
    }
}

@Composable fun RepoSettingsTab(vm: MainVm, close: () -> Unit) {
    val r = vm.sel ?: return
    var desc by remember(r.id) { mutableStateOf(r.description ?: "") }; var confirm by remember { mutableStateOf(false) }; var typed by remember { mutableStateOf("") }
    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(desc, { desc = it }, label = { Text("Description") }, modifier = Modifier.fillMaxWidth())
        Button({ vm.updateRepo(UpdateRepoReq(description = desc)) }) { Text("Save description") }
        OutlinedButton({ vm.updateRepo(UpdateRepoReq(isPrivate = !r.isPrivate)) }) { Text(if (r.isPrivate) "Make public" else "Make private") }
        OutlinedButton({ vm.updateRepo(UpdateRepoReq(archived = !r.archived)) }) { Text(if (r.archived) "Unarchive" else "Archive") }
        OutlinedButton({ confirm = true }) { Text("Delete repository") }
    }
    if (confirm) AlertDialog({ confirm = false }, title = { Text("Delete ${r.fullName}?") }, text = { Column { Text("This cannot be undone. Type the repository name to confirm."); OutlinedTextField(typed, { typed = it }) } },
        confirmButton = { TextButton({ vm.deleteRepo(); confirm = false; close() }, enabled = typed == r.name) { Text("Delete") } }, dismissButton = { TextButton({ confirm = false }) { Text("Cancel") } })
}

@Composable fun UploadScreen(vm: MainVm, mode: Int, setMode: (Int) -> Unit) {
    val ctx = LocalContext.current
    var dir by remember { mutableStateOf("") }; var msg by remember { mutableStateOf("Upload via GitHub Hub Pro") }; var overwrite by remember { mutableStateOf(true) }
    val zipPick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { u -> u?.let { vm.pickZip(it) } }
    val folderPick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { u -> u?.let { vm.pickFolder(it) } }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) { listOf("ZIP", "Folder").forEachIndexed { i, t -> SegmentedButton(mode == i, { setMode(i) }, SegmentedButtonDefaults.itemShape(i, 2)) { Text(t) } } }
            Title("Destination (account: ${vm.active})")
            Picker("Repository", vm.sel?.fullName ?: "select", vm.repos.map { it.fullName }, { n -> vm.repos.firstOrNull { it.fullName == n }?.let { vm.select(it) } })
            if (vm.sel != null) Picker("Branch", vm.branch, vm.branches.map { it.name }, { vm.setBranch(it) })
            OutlinedTextField(dir, { dir = it }, label = { Text("Target directory (empty = root)") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
            OutlinedTextField(msg, { msg = it }, label = { Text("Commit message") }, modifier = Modifier.fillMaxWidth())
            Row(verticalAlignment = Alignment.CenterVertically) { Switch(overwrite, { overwrite = it }); Spacer(Modifier.width(8.dp)); Text(if (overwrite) "Replace files that already exist in the repo" else "Skip files that already exist") }
            Text("Changed files are replaced by the new version, identical files are skipped, new files are added. Files not in your upload are never deleted.", style = MaterialTheme.typography.bodySmall)
        }
        if (mode == 0) {
            item { Button({ zipPick.launch(arrayOf("application/zip", "application/x-zip-compressed", "application/octet-stream")) }) { Text(if (vm.zipUri == null) "Select ZIP" else "Change ZIP") } }
            if (vm.zipItems.isNotEmpty()) {
                val files = vm.zipItems.filter { !it.dir }
                item {
                    HubCard {
                        Text("${files.size} files, ${vm.zipItems.count { it.dir }} folders, extracted ${fmtSize(files.sumOf { it.size })}")
                        Text("Selected: ${vm.zipSelected.size}   Unsafe entries blocked: ${vm.zipItems.count { !it.safe }}", style = MaterialTheme.typography.bodySmall)
                        Row { TextButton({ vm.zipSelected.clear(); vm.zipSelected.addAll(files.filter { it.safe }.map { it.path }) }) { Text("All") }; TextButton({ vm.zipSelected.clear() }) { Text("None") } }
                    }
                }
                items(files.take(1500)) { f ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(f.path in vm.zipSelected, { c -> if (c) vm.zipSelected.add(f.path) else vm.zipSelected.remove(f.path) }, enabled = f.safe)
                        Mono(f.path + (if (!f.safe) "  [blocked: unsafe path]" else ""), Modifier.weight(1f)); Text(fmtSize(f.size), style = MaterialTheme.typography.labelSmall)
                    }
                }
                item { Button({ vm.uploadZip(dir, msg, overwrite) }, enabled = vm.sel != null && vm.zipSelected.isNotEmpty() && !vm.busy, modifier = Modifier.fillMaxWidth()) { Text("Upload ${vm.zipSelected.size} files") } }
            }
        } else {
            item { Button({ folderPick.launch(null) }) { Text(if (vm.folderFiles.isEmpty()) "Select folder" else "Change folder") } }
            if (vm.folderFiles.isNotEmpty()) {
                item { Text("${vm.folderFiles.size} files, selected ${vm.folderSelected.size}"); Row { TextButton({ vm.folderSelected.clear(); vm.folderSelected.addAll(vm.folderFiles.map { it.first }) }) { Text("All") }; TextButton({ vm.folderSelected.clear() }) { Text("None") } } }
                items(vm.folderFiles.take(1500)) { (p, _) -> Row(verticalAlignment = Alignment.CenterVertically) { Checkbox(p in vm.folderSelected, { c -> if (c) vm.folderSelected.add(p) else vm.folderSelected.remove(p) }); Mono(p) } }
                item { Button({ vm.uploadFolder(dir, msg, overwrite) }, enabled = vm.sel != null && vm.folderSelected.isNotEmpty() && !vm.busy, modifier = Modifier.fillMaxWidth()) { Text("Upload ${vm.folderSelected.size} files") } }
            }
        }
    }
}
