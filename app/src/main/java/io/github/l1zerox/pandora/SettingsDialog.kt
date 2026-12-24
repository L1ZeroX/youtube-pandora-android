package io.github.l1zerox.pandora

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle

internal enum class SettingsPage(val label: String) {
    LOOK("外観"), TRANSFER("通信"), BUBBLE("バブル"), UPDATES("更新")
}

@Composable
internal fun SettingsDialog(p: Preferences,busy: Boolean,page: SettingsPage,onPage: (SettingsPage)->Unit,
    onBackground: ()->Unit,onLogs: ()->Unit,onDismiss: ()->Unit) {
    val colors=MaterialTheme.colorScheme
    Dialog(onDismissRequest=onDismiss,properties=DialogProperties(usePlatformDefaultWidth=false)) {
        Surface(modifier=Modifier.widthIn(max=520.dp).fillMaxWidth(.94f).padding(vertical=16.dp),
            shape=RoundedCornerShape(26.dp),color=colors.surface,contentColor=colors.onSurface) {
            Column(Modifier.padding(horizontal=17.dp,vertical=14.dp),verticalArrangement=Arrangement.spacedBy(12.dp)) {
                Row(verticalAlignment=Alignment.CenterVertically) {
                    Text("環境設定",fontWeight=FontWeight.Bold,fontSize=21.sp,modifier=Modifier.weight(1f))
                    TextButton(onClick=onDismiss,colors=ButtonDefaults.textButtonColors(contentColor=accentInk())) { Text("閉じる") }
                }
                ChoiceStrip(SettingsPage.entries.map { it.label },page.ordinal) { onPage(SettingsPage.entries[it]) }
                key(page) {
                    Column(Modifier.weight(1f,fill=false).verticalScroll(rememberScrollState()).padding(vertical=4.dp),
                        verticalArrangement=Arrangement.spacedBy(12.dp)) {
                        when(page) {
                            SettingsPage.LOOK -> {
                                GlassPicker(p)
                                SettingsSwitch("ダークモード",p.dark) { Store.preferences(p.copy(dark=it)) }
                                if(BuildConfig.BETA) SettingsSwitch("UIアニメーション",p.uiMotion,
                                    description="タブの切り替え、詳細設定の開閉、貼り付けの合図、ジャケットの光") {
                                    Store.preferences(p.copy(uiMotion=it))
                                }
                                Button(onClick=onBackground,modifier=Modifier.fillMaxWidth(),shape=RoundedCornerShape(15.dp)) {
                                    Text("背景をプレビュー・調整")
                                }
                                HorizontalDivider(color=colors.onSurface.copy(alpha=.12f))
                                Text("ライブラリーのパネル",fontWeight=FontWeight.Bold)
                                LibraryAppearanceControls(p,Store::preferences)
                            }
                            SettingsPage.TRANSFER -> TransferSettings(p,busy)
                            SettingsPage.BUBBLE -> BubbleSettings(p)
                            SettingsPage.UPDATES -> UpdateSettings(busy,onLogs,onDismiss)
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun SettingsSwitch(label: String,checked: Boolean,enabled: Boolean=true,description: String="",
    onChange: (Boolean)->Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min=48.dp).toggleable(checked,enabled,Role.Switch,onChange),
        verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)) {
        Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(3.dp)) {
            Text(label,fontSize=15.sp,lineHeight=21.sp,fontWeight=FontWeight.Medium)
            if(description.isNotEmpty()) Hint(description)
        }
        Switch(checked=checked,onCheckedChange=null,enabled=enabled)
    }
}

@Composable
private fun Hint(text: String) {
    Text(text,color=MaterialTheme.colorScheme.onSurfaceVariant,fontSize=13.sp,lineHeight=19.sp)
}

@Composable
private fun TransferSettings(p: Preferences,busy: Boolean) {
    val levels=listOf(1,DEFAULT_FRAGMENTS,8)
    Text("分割データの同時取得",fontWeight=FontWeight.Bold)
    Hint("分割配信の動画や音楽が対象です。単一ファイルと範囲指定には適用されません。")
    ChoiceStrip(listOf("1並列","4並列","8並列"),levels.indexOf(fragmentCount(p.concurrentFragments)),!busy) {
        Store.preferences(p.copy(concurrentFragments=levels[it]))
    }
    Text(when(p.concurrentFragments) {
        1 -> "安定重視。通信エラーが続くときにおすすめです。"
        8 -> "高速回線向け。配信元によっては通信が制限されます。"
        else -> "標準設定。通信の待ち時間を減らします。"
    },modifier=Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.primary.copy(alpha=.12f),
        RoundedCornerShape(12.dp)).padding(12.dp),fontSize=13.sp,lineHeight=19.sp)
    HorizontalDivider(color=MaterialTheme.colorScheme.onSurface.copy(alpha=.12f))
    SettingsSwitch("プレイリスト全体を追加",p.playlists,!busy,"オフの場合は動画1件を追加します。") {
        Store.preferences(p.copy(playlists=it))
    }
    if(busy) Hint("処理が終わると変更できます。")
}

@Composable
private fun UpdateSettings(busy: Boolean,onLogs: ()->Unit,onDismiss: ()->Unit) {
    val context=LocalContext.current
    val update by AppUpdates.state.collectAsStateWithLifecycle()
    val apk by ApkUpdates.state.collectAsStateWithLifecycle()
    val button=Modifier.fillMaxWidth()
    val shape=RoundedCornerShape(14.dp)
    val ink=ButtonDefaults.outlinedButtonColors(contentColor=accentInk())
    Text("アプリ  v${BuildConfig.VERSION_NAME}",fontWeight=FontWeight.Bold)
    if(apk.release != null) OutlinedButton(onClick={onDismiss(); openAppUpdate(context)},modifier=button,colors=ink,shape=shape) {
        Text("アプリの更新状況")
    }
    Button(onClick={onDismiss(); AppUpdates.check(manual=true)},modifier=button,enabled=!update.checking,shape=shape) {
        Text(if(update.checking) "確認中…" else "新しいバージョンを確認")
    }
    OutlinedButton(onClick={onDismiss(); AppUpdates.check(manual=true,beta=!BuildConfig.BETA,offer=true)},
        modifier=button,enabled=!update.checking,colors=ink,shape=shape) {
        Text(if(BuildConfig.BETA) "リリース版に戻す" else "ベータ版をダウンロード")
    }
    Hint(if(BuildConfig.BETA) "正式版への切り替えは、現在より新しい正式版が公開されると利用できます。"
        else "新しいバージョンは起動時にお知らせします。")
    HorizontalDivider(color=MaterialTheme.colorScheme.onSurface.copy(alpha=.12f))
    Text("ダウンロードエンジンとログ",fontWeight=FontWeight.Bold)
    OutlinedButton(onClick={onDismiss(); ExtractorUpdates.owner(context).check(manual=true)},
        modifier=button,enabled=!busy,colors=ink,shape=shape) { Text("yt-dlpを更新") }
    OutlinedButton(onClick={onDismiss(); onLogs()},modifier=button,colors=ink,shape=shape) { Text("処理ログを見る") }
    Hint("ライブ配信やログインが必要な動画は非対応です。")
}
