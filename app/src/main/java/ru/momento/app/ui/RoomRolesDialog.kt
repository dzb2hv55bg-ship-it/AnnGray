package ru.momento.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.weight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import ru.momento.app.network.MomentoApiClient
import ru.momento.app.network.RemoteSpaceMember
import ru.momento.app.network.RemoteSpaceRole

private val roomPermissionOptions = listOf(
    "moments.add" to "Добавлять свои моменты",
    "moments.delete_own" to "Удалять свои моменты",
    "moments.delete_any" to "Удалять моменты участников",
    "timeline.read" to "Просматривать шкалу времени",
    "timeline.pin" to "Закреплять важные моменты",
    "comments.create" to "Оставлять комментарии",
    "comments.moderate" to "Модерировать комментарии",
    "members.invite" to "Приглашать участников",
    "members.review" to "Рассматривать заявки",
    "members.remove" to "Удалять участников",
    "invites.manage" to "Управлять приглашениями",
    "room.edit" to "Изменять комнату",
    "room.publish" to "Публиковать комнату",
    "room.archive" to "Архивировать комнату",
    "room.delete" to "Удалять комнату",
    "film.view" to "Просматривать фильм комнаты",
    "film.edit" to "Монтировать фильм комнаты",
    "film.export" to "Экспортировать фильм"
)

@Composable
fun RoomRolesDialog(
    accessToken: String,
    roomId: String,
    client: MomentoApiClient,
    onDismiss: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var roles by remember(roomId) { mutableStateOf<List<RemoteSpaceRole>>(emptyList()) }
    var members by remember(roomId) { mutableStateOf<List<RemoteSpaceMember>>(emptyList()) }
    var canManage by remember(roomId) { mutableStateOf(false) }
    var loading by remember(roomId) { mutableStateOf(true) }
    var error by remember(roomId) { mutableStateOf<String?>(null) }
    var roleName by remember(roomId) { mutableStateOf("") }
    var selectedPermissions by remember(roomId) { mutableStateOf(setOf("moments.add", "timeline.read", "film.view")) }
    var editingRoleId by remember(roomId) { mutableStateOf<String?>(null) }
    var expandedMemberId by remember(roomId) { mutableStateOf<String?>(null) }

    suspend fun reload() {
        loading = true
        try {
            val roleResult = client.listSpaceRoles(accessToken, roomId)
            val memberResult = client.listSpaceMembers(accessToken, roomId)
            roles = roleResult.items
            members = memberResult.items
            canManage = roleResult.canManage && memberResult.canManage
            error = null
        } catch (failure: Exception) {
            error = failure.message ?: "Не удалось загрузить роли комнаты"
        } finally {
            loading = false
        }
    }

    LaunchedEffect(accessToken, roomId) { reload() }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Роли и права комнаты") },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().heightIn(max = 560.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (loading) LinearProgressIndicator(Modifier.fillMaxWidth())
                error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
                Text("Роли", style = MaterialTheme.typography.titleMedium)
                roles.forEach { role ->
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.weight(1f)) {
                            Text(role.name, style = MaterialTheme.typography.bodyLarge)
                            Text("${role.permissions.size} прав", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        if (canManage && !role.isSystem) {
                            TextButton(onClick = {
                                editingRoleId = role.id
                                roleName = role.name
                                selectedPermissions = role.permissions.toSet()
                            }) { Text("Изменить") }
                            TextButton(onClick = {
                                scope.launch {
                                    runCatching { client.deleteSpaceRole(accessToken, roomId, role.id) }
                                        .onSuccess { reload() }
                                        .onFailure { error = it.message ?: "Не удалось удалить роль" }
                                }
                            }) { Text("Удалить") }
                        }
                    }
                }
                if (canManage) {
                    Text(if (editingRoleId == null) "Создать роль" else "Изменить роль", style = MaterialTheme.typography.titleMedium)
                    OutlinedTextField(
                        value = roleName,
                        onValueChange = { roleName = it.take(40) },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        label = { Text("Название роли") }
                    )
                    roomPermissionOptions.forEach { (permission, label) ->
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                            Checkbox(
                                checked = permission in selectedPermissions,
                                onCheckedChange = { checked ->
                                    selectedPermissions = if (checked) selectedPermissions + permission else selectedPermissions - permission
                                }
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(label, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            enabled = roleName.trim().length >= 2 && !loading,
                            onClick = {
                                scope.launch {
                                    try {
                                        if (editingRoleId == null) client.createSpaceRole(accessToken, roomId, roleName.trim(), selectedPermissions.toList())
                                        else client.updateSpaceRole(accessToken, roomId, editingRoleId!!, roleName.trim(), selectedPermissions.toList())
                                        roleName = ""
                                        selectedPermissions = setOf("moments.add", "timeline.read", "film.view")
                                        editingRoleId = null
                                        reload()
                                    } catch (failure: Exception) {
                                        error = failure.message ?: "Не удалось сохранить роль"
                                    }
                                }
                            }
                        ) { Text(if (editingRoleId == null) "Создать" else "Сохранить") }
                        if (editingRoleId != null) {
                            OutlinedButton(onClick = {
                                editingRoleId = null
                                roleName = ""
                                selectedPermissions = setOf("moments.add", "timeline.read", "film.view")
                            }) { Text("Отмена") }
                        }
                    }
                }
                Text("Участники", style = MaterialTheme.typography.titleMedium)
                members.forEach { member ->
                    MemberRoleRow(
                        member = member,
                        roles = roles.filter { it.roleKey != "OWNER" },
                        canManage = canManage && member.roleKey != "OWNER",
                        expanded = expandedMemberId == member.userId,
                        onExpand = { expandedMemberId = if (expandedMemberId == member.userId) null else member.userId },
                        onAssign = { role ->
                            expandedMemberId = null
                            scope.launch {
                                try {
                                    client.assignSpaceRole(accessToken, roomId, member.userId, role.id)
                                    reload()
                                } catch (failure: Exception) {
                                    error = failure.message ?: "Не удалось назначить роль"
                                }
                            }
                        }
                    )
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Готово") } }
    )
}

@Composable
private fun MemberRoleRow(
    member: RemoteSpaceMember,
    roles: List<RemoteSpaceRole>,
    canManage: Boolean,
    expanded: Boolean,
    onExpand: () -> Unit,
    onAssign: (RemoteSpaceRole) -> Unit
) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.weight(1f)) {
            Text(member.displayName, style = MaterialTheme.typography.bodyMedium)
            Text(member.roleName, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (canManage) {
            Box {
                TextButton(onClick = onExpand) { Text("Назначить") }
                DropdownMenu(expanded = expanded, onDismissRequest = onExpand) {
                    roles.forEach { role ->
                        DropdownMenuItem(text = { Text(role.name) }, onClick = { onAssign(role) })
                    }
                }
            }
        }
    }
}
