package com.githubhub.pro

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.githubhub.pro.ui.*

class MainActivity : ComponentActivity() {
    private val vm: MainVm by viewModels()
    @OptIn(ExperimentalMaterial3Api::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            HubTheme {
                val snack = remember { SnackbarHostState() }
                LaunchedEffect(Unit) { vm.toast.collect { snack.showSnackbar(it) } }
                var tab by remember { mutableIntStateOf(0) }
                var buildTab by remember { mutableIntStateOf(0) }
                var uploadMode by remember { mutableIntStateOf(0) }
                var repoOpen by remember { mutableStateOf(false) }
                if (!vm.loggedIn) { Scaffold(snackbarHost = { SnackbarHost(snack) }) { LoginScreen(vm, Modifier.padding(it)) } ; return@HubTheme }
                val go: (Int, Int) -> Unit = { t, sub -> tab = t; if (t == 3) buildTab = sub; if (t == 2) uploadMode = sub; if (t == 1) repoOpen = false }
                Scaffold(
                    snackbarHost = { SnackbarHost(snack) },
                    bottomBar = {
                        NavigationBar {
                            listOf("Home" to Icons.Filled.Home, "Repos" to Icons.Filled.Folder, "Upload" to Icons.Filled.CloudUpload, "Builds" to Icons.Filled.Build, "Settings" to Icons.Filled.Settings)
                                .forEachIndexed { i, (l, ic) -> NavigationBarItem(selected = tab == i, onClick = { tab = i }, icon = { Icon(ic, l) }, label = { Text(l) }) }
                        }
                    },
                ) { pad ->
                    Column(Modifier.padding(pad).fillMaxSize()) {
                        if (vm.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                        vm.progress?.let { Row { Text(it, Modifier.weight(1f).padding(8.dp), style = MaterialTheme.typography.labelMedium); TextButton({ vm.cancelOp() }) { Text("Cancel") } } }
                        when (tab) {
                            0 -> HomeScreen(vm, go)
                            1 -> ReposScreen(vm, repoOpen) { repoOpen = it }
                            2 -> UploadScreen(vm, uploadMode) { uploadMode = it }
                            3 -> BuildsScreen(vm, buildTab) { buildTab = it }
                            else -> SettingsScreen(vm)
                        }
                    }
                }
            }
        }
    }
}
