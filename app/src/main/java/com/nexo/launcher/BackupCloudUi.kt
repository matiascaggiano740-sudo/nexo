package com.nexo.launcher

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

@Composable
internal fun BackupCloudUi(
    client: CloudBackupClient,
    exportCloudJson: () -> String,
    exportLocalFile: () -> Unit,
    importLocalFile: () -> Unit,
    onRestoreRequest: (String) -> Unit,
    onClose: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var accountEmail by remember { mutableStateOf(client.currentEmail().orEmpty()) }
    var password by remember { mutableStateOf("") }
    var account by remember { mutableStateOf(client.currentEmail()) }
    var status by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    fun runTask(task: suspend () -> String) {
        if (busy) return
        busy = true
        status = ""
        scope.launch {
            try { status = task() } catch (e: Exception) { status = e.message ?: "No se pudo completar la operación." }
            finally { busy = false; password = ""; account = client.currentEmail() }
        }
    }
    val signedIn = account != null
    AlertDialog(
        onDismissRequest = { if (!busy) onClose() },
        title = { Text("Respaldo de NEXO") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (signedIn) {
                    Text("Cuenta: ${account.orEmpty()}")
                    Text("La contraseña no se guarda. La sesión se protege con el cifrado de Android.")
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(enabled = !busy, onClick = {
                            runTask { client.saveBackup(exportCloudJson()); "Copia guardada en la nube." }
                        }) { Text("Guardar en nube") }
                        Button(enabled = !busy, onClick = {
                            busy = true
                            scope.launch {
                                try { onRestoreRequest(client.fetchBackup()) }
                                catch (e: Exception) { status = e.message ?: "No se pudo descargar la copia." }
                                finally { busy = false }
                            }
                        }) { Text("Restaurar nube") }
                    }
                    TextButton(enabled = !busy, onClick = { runTask { client.signOut(); "Se cerró la sesión." } }) { Text("Cerrar sesión") }
                } else {
                    OutlinedTextField(
                        value = accountEmail,
                        onValueChange = { accountEmail = it.trim() },
                        label = { Text("Correo") },
                        singleLine = true,
                        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = KeyboardType.Email)
                    )
                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it },
                        label = { Text("Contraseña") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = KeyboardType.Password)
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(enabled = !busy && accountEmail.contains("@") && password.length >= 8, onClick = {
                            val email = accountEmail.trim(); val pass = password
                            runTask { client.signIn(email, pass); "Sesión iniciada." }
                        }) { Text("Iniciar sesión") }
                        TextButton(enabled = !busy && accountEmail.contains("@") && password.length >= 8, onClick = {
                            val email = accountEmail.trim(); val pass = password
                            runTask { client.signUp(email, pass) }
                        }) { Text("Crear cuenta") }
                    }
                    Text("Usá tu correo y contraseña para guardar la copia y recuperarla en otro teléfono.")
                }
                if (busy) CircularProgressIndicator()
                if (status.isNotBlank()) Text(status)
            }
        },
        confirmButton = { TextButton(enabled = !busy, onClick = onClose) { Text("Listo") } },
        dismissButton = {
            Row {
                TextButton(enabled = !busy, onClick = importLocalFile) { Text("Importar archivo") }
                TextButton(enabled = !busy, onClick = exportLocalFile) { Text("Exportar archivo") }
            }
        }
    )
}
