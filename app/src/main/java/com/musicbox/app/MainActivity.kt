package com.musicbox.app
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { MusicBoxApp() }
    }
}
@Composable
private fun MusicBoxApp() {
    MaterialTheme(colorScheme = darkColorScheme()) {
        var selected by remember { mutableStateOf("首页") }
        Scaffold(bottomBar = {
            NavigationBar {
                listOf("首页", "搜索", "我的音乐", "设置").forEach { item ->
                    NavigationBarItem(selected == item, { selected = item }, icon = {}, label = { Text(item) })
                }
            }
        }) { padding ->
            LazyColumn(Modifier.fillMaxSize().padding(padding).padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)) {
                item {
                    Text("MusicBox", style = MaterialTheme.typography.headlineLarge)
                    Text("你的独立音乐空间", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                item {
                    Card { Column(Modifier.padding(18.dp)) {
                        Text(selected, style = MaterialTheme.typography.titleLarge)
                        Spacer(Modifier.height(8.dp))
                        Text("开发骨架：后续接入授权音乐源、搜索、播放和下载。")
                    } }
                }
            }
        }
    }
}
