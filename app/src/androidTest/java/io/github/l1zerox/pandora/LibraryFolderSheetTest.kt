package io.github.l1zerox.pandora

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import java.util.UUID

class LibraryFolderSheetTest {
    @get:Rule val screen=createComposeRule()

    @Test fun createDirectlyFromFolderPathWithKeyboard() {
        var opened=""
        val name="ドライブ "+UUID.randomUUID()
        try {
            screen.setContent { MaterialTheme {
                var editing by remember { mutableStateOf(false) }
                LibraryFolderPath(null,{},{},{},onCreate={editing=true})
                if(editing) LibraryFolderDialog(LIBRARY_FOLDER_ROOT,onSelect={opened=it},onDismiss={editing=false},initiallyCreating=true)
            } }
            screen.onNodeWithText("新規フォルダー").performClick()
            screen.onNodeWithText("作成").assertIsNotEnabled()
            screen.onNode(hasSetTextAction()).performTextInput(name)
            screen.onNode(hasSetTextAction()).performImeAction()
            screen.runOnIdle { assertEquals(name,LibraryExtras.state.value.folders.single { it.id==opened }.name) }
            screen.onNode(hasSetTextAction()).assertDoesNotExist()
        } finally { if(opened.isNotEmpty()) LibraryExtras.deleteFolder(opened) }
    }

    @Test fun createAndMoveSelectionFromTheSameSheet() {
        val marker=UUID.randomUUID().toString()
        val items=listOf("content://folder-test/$marker/a","content://folder-test/$marker/b")
        val original=LibraryExtras.createFolder("旧 $marker",items)
        val name="通勤 $marker"
        var moved=false
        try {
            screen.setContent { MaterialTheme {
                var visible by remember { mutableStateOf(true) }
                if(visible) LibraryFolderDialog("",onSelect={},onDismiss={visible=false},moving=items,onMoved={moved=true; visible=false})
            } }
            screen.onNodeWithText("移動先を選択").assertIsDisplayed()
            screen.onNodeWithText("新規フォルダーを作成").performClick()
            screen.onNode(hasSetTextAction()).performTextInput(name)
            screen.onNodeWithText("作成して2件を移動").performClick()
            screen.runOnIdle {
                assertTrue(moved)
                assertEquals(items,LibraryExtras.state.value.folders.single { it.name==name }.uris)
                assertTrue(LibraryExtras.state.value.folders.single { it.id==original }.uris.isEmpty())
            }
        } finally {
            LibraryExtras.deleteFolder(original)
            LibraryExtras.state.value.folders.firstOrNull { it.name==name }?.let { LibraryExtras.deleteFolder(it.id) }
        }
    }

    @Test fun renameAndConfirmDeletionOfTheOpenFolder() {
        val name="旅行 "+UUID.randomUUID()
        val id=LibraryExtras.createFolder(name)
        var opened=id
        try {
            screen.setContent { MaterialTheme { LibraryFolderDialog(id,onSelect={opened=it},onDismiss={}) } }
            screen.onNodeWithContentDescription("${name}の操作").performClick()
            screen.onNodeWithText("名前を変更").performClick()
            screen.onNode(hasSetTextAction()).performTextReplacement("新しい$name")
            screen.onNodeWithText("変更を保存").performClick()
            screen.onNodeWithContentDescription("新しい${name}の操作").performClick()
            screen.onNodeWithText("削除").performClick()
            screen.runOnIdle { assertTrue(LibraryExtras.state.value.folders.any { it.id==id }) }
            screen.onNodeWithText("フォルダーを削除する").performClick()
            screen.runOnIdle {
                assertEquals(LIBRARY_FOLDER_ROOT,opened)
                assertTrue(LibraryExtras.state.value.folders.none { it.id==id })
            }
        } finally { LibraryExtras.deleteFolder(id) }
    }
}
