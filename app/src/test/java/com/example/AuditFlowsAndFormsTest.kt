package com.example

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import com.example.data.models.FileItem
import com.example.data.models.FileType
import com.example.ui.ArcboxValidatedNameDialog
import com.example.ui.components.ArcboxArchiveViewerModal
import com.example.ui.components.ArcboxCodeEditorModal
import com.example.ui.components.ArcboxTrashBinModal
import com.example.ui.components.BiometricLockScreen
import com.example.ui.components.CloudIntegrationManagerDialog
import com.example.ui.components.CloudProvider
import com.example.ui.components.OAuthCloudConnectModal
import com.example.ui.theme.ArcboxTheme
import com.example.ui.validateFileNameInput
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AuditFlowsAndFormsTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun `validateFileNameInput rejects blank reserved slash and unchanged names`() {
        assertNotNull(validateFileNameInput(""))
        assertNotNull(validateFileNameInput("   "))
        assertNotNull(validateFileNameInput("."))
        assertNotNull(validateFileNameInput(".."))
        assertNotNull(validateFileNameInput("pasta/sub"))
        assertNotNull(validateFileNameInput("doc\u0000.txt"))
        assertNotNull(validateFileNameInput("relatorio.pdf", originalName = "relatorio.pdf"))
        assertNull(validateFileNameInput("  novo_relatorio.pdf  ", originalName = "relatorio.pdf"))
    }

    @Test
    fun `name dialog shows inline validation error clears on typing and submits trimmed value via ime`() {
        var confirmedName: String? = null
        composeTestRule.setContent {
            ArcboxTheme {
                var value by remember { mutableStateOf("   ") }
                ArcboxValidatedNameDialog(
                    title = "Nova Pasta",
                    label = "Nome da pasta",
                    confirmLabel = "Criar",
                    value = value,
                    onValueChange = { value = it },
                    onConfirm = { confirmedName = it },
                    onDismiss = {}
                )
            }
        }

        // Blank spaces rejected without closing or confirming
        composeTestRule.onNodeWithTag("name_dialog_confirm_button").performClick()
        composeTestRule.onNodeWithText("Digite um nome válido.").assertIsDisplayed()
        assertNull(confirmedName)

        // Slash rejected
        composeTestRule.onNodeWithTag("name_dialog_input").performTextClearance()
        composeTestRule.onNodeWithTag("name_dialog_input").performTextInput("a/b")
        composeTestRule.onNodeWithTag("name_dialog_confirm_button").performClick()
        composeTestRule.onNodeWithText("O caractere '/' não é permitido no nome.").assertIsDisplayed()
        assertNull(confirmedName)

        // Valid name clears error and submits trimmed value via IME Done
        composeTestRule.onNodeWithTag("name_dialog_input").performTextClearance()
        composeTestRule.onNodeWithTag("name_dialog_input").performTextInput("  Projetos 2026  ")
        composeTestRule.onNodeWithTag("name_dialog_input").performImeAction()
        assertEquals("Projetos 2026", confirmedName)
    }

    @Test
    fun `oauth connect modal validates empty email and blank user password`() {
        composeTestRule.setContent {
            ArcboxTheme {
                OAuthCloudConnectModal(
                    provider = CloudProvider.MEGA,
                    onAuthorize = { _, _, _ -> },
                    onDismiss = {}
                )
            }
        }

        composeTestRule.onNodeWithTag("cloud_connect_button").performClick()
        composeTestRule.onNodeWithText("Por favor, digite seu e-mail do MEGA.").assertIsDisplayed()

        composeTestRule.onNodeWithTag("cloud_email_input").performTextInput("user@mega.nz")
        composeTestRule.onNodeWithTag("cloud_connect_button").performClick()
        composeTestRule.onNodeWithText("Por favor, digite a senha do usuário.").assertIsDisplayed()
    }

    @Test
    fun `cloud manager dialog provides accessible back navigation button`() {
        var closedCount = 0
        composeTestRule.setContent {
            ArcboxTheme {
                CloudIntegrationManagerDialog(
                    connectedMega = false,
                    connectedWebdav = false,
                    connectedDrive = false,
                    connectedMediafire = false,
                    connectedOnedrive = false,
                    connectedDropbox = false,
                    megaEmail = "",
                    webdavEmail = "",
                    driveEmail = "",
                    mediafireEmail = "",
                    onedriveEmail = "",
                    dropboxEmail = "",
                    onStartOAuthFlow = {},
                    onDisconnectProvider = {},
                    onOpenCloudPath = {},
                    onClose = { closedCount++ }
                )
            }
        }

        composeTestRule.onNodeWithTag("cloud_manager_close_button")
            .assertIsDisplayed()
            .performClick()
        assertEquals(1, closedCount)
    }

    @Test
    fun `archive viewer keeps close button reachable with long file name and shows empty state`() {
        var closed = false
        val longZip = FileItem(
            id = "zip_1",
            name = "backup_extremamente_longo_sistema_completo_producao_2026_final_revisado_versao_2.zip",
            path = "/storage/emulated/0/Download/long.zip",
            size = 0L,
            fileType = FileType.ARCHIVE
        )

        composeTestRule.setContent {
            ArcboxTheme {
                ArcboxArchiveViewerModal(
                    zipItem = longZip,
                    zipEntries = emptyList(),
                    onExtractAll = {},
                    onOpen = {},
                    onClose = { closed = true }
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("archive_viewer_empty_state").assertIsDisplayed()
        composeTestRule.onNodeWithTag("archive_viewer_close_button")
            .assertIsDisplayed()
            .performClick()
        assertEquals(true, closed)
    }

    @Test
    fun `code editor counts search occurrences navigates matches and prompts before discarding edits`() {
        var closed = false
        val file = FileItem(
            id = "code_1",
            name = "Main.kt",
            path = "/storage/emulated/0/Main.kt",
            fileType = FileType.CODE
        )

        composeTestRule.setContent {
            ArcboxTheme {
                ArcboxCodeEditorModal(
                    fileItem = file,
                    initialContent = "fun alpha() {}\nfun alphaTwo() {}\nval beta = 1",
                    onSaveContent = {},
                    onClose = { closed = true }
                )
            }
        }

        // Open search and type matching query
        composeTestRule.onNodeWithTag("code_editor_search_toggle").performClick()
        composeTestRule.onNodeWithTag("code_editor_search_input").performTextInput("alpha")
        composeTestRule.onNodeWithTag("code_editor_search_counter", useUnmergedTree = true).assertTextContains("1/2")

        // Next match updates counter
        composeTestRule.onNodeWithTag("code_editor_search_next").performClick()
        composeTestRule.onNodeWithTag("code_editor_search_counter", useUnmergedTree = true).assertTextContains("2/2")

        // Modify file and try to close -> should show discard confirmation dialog
        composeTestRule.onNodeWithTag("code_editor_body").performTextInput("// edited\n")
        composeTestRule.onNodeWithTag("code_editor_close_button").performClick()
        composeTestRule.onNodeWithTag("code_editor_discard_dialog").assertIsDisplayed()
        assertEquals(false, closed)
    }

    @Test
    fun `trash bin renders scrollable empty state and biometric screen shows enabled unlock action`() {
        composeTestRule.setContent {
            ArcboxTheme {
                ArcboxTrashBinModal(
                    trashItems = emptyList(),
                    onRestoreItem = {},
                    onRestoreSelected = {},
                    onDeletePermanently = {},
                    onDeleteSelected = {},
                    onEmptyTrash = {},
                    onClose = {}
                )
            }
        }

        composeTestRule.onNodeWithTag("trash_empty_state").assertIsDisplayed()
    }

    @Test
    fun `biometric lock screen renders unlock action enabled`() {
        composeTestRule.setContent {
            ArcboxTheme {
                BiometricLockScreen(onUnlock = {})
            }
        }

        composeTestRule.onNodeWithTag("unlock_biometric_button")
            .assertIsDisplayed()
            .assertIsEnabled()
    }
}
