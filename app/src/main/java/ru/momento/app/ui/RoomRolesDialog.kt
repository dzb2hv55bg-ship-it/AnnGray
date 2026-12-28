package ru.momento.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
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

// Only permissions currently enforced by the server are exposed in this editor.
private val roomPermissionOptions = listOf(
    "room.publish" to "Публиковать комнату",
    "members.invite" to "Приглашать участников",
    "members.review" to "Рассматривать заявки на вступление",
    "members.remove" to "Удалять участников",
    "invites.manage" to "Отзывать приглашения",
    "moments.add" to "Добавлять свои моменты",
    "timeline.read" to "Просматривать ленту и закреплённые моменты",
    "timeline.pin" to "Закреплять важные моменты",
    "comments.create" to "Писать комментарии",
    "comments.moderate" to "Удалять комментарии участников",
    "film.view" to "Просматривать общий фильм комнаты",
    "film.edit" to "Совместно монтировать фильм комнаты"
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
    var canRemoveMembers by remember(roomId) { mutableStateOf(false) }
    var memberToRemove by remember(roomId) { mutableStateOf<RemoteSpaceMember?>(null) }
    var loading by remember(roomId) { mutableStateOf(true) }
    var error by remember(roomId) { mutableStateOf<String?>(null) }
    var roleName by remember(roomId) { mutableStateOf("") }
    var selectedPermissions by remember(roomId) { mutableStateOf(setOf("moments.add")) }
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
            canRemoveMembers = memberResult.canRemoveMembers
            error = null
        } catch (failure: Exception) {
            error = failure.message ?: "Не удалось загрузить роли комнаты"
        } finally {
            loading = false
        }
    }

    LaunchedEffect(accessToken, roomId) { reload() }

    AlertDialog(
        icon = { JournalDialogLabel("Участники", false) },
        tonalElevation = 0.dp,
        titleContentColor = androidx.compose.material3.MaterialTheme.colorScheme.onSurface,
        shape = androidx.compose.foundation.shape.RoundedCornerShape(28.dp),
        containerColor = androidx.compose.material3.MaterialTheme.colorScheme.surfaceContainerLow,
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
                Text(
                    "Только создатель назначает роли и права. Полный доступ создателя нельзя передать другому участнику.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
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
                                        selectedPermissions = setOf("moments.add")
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
                                selectedPermissions = setOf("moments.add")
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
                        canRemove = canRemoveMembers && !member.isSelf && member.roleKey != "OWNER",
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
                        },
                        onRemove = { memberToRemove = member }
                    )
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Готово") } }
    )

    memberToRemove?.let { member ->
        AlertDialog(
            icon = { JournalDialogLabel("Изменение доступа", true) },
            tonalElevation = 0.dp,
            titleContentColor = androidx.compose.material3.MaterialTheme.colorScheme.error,
            shape = androidx.compose.foundation.shape.RoundedCornerShape(28.dp),
            containerColor = androidx.compose.material3.MaterialTheme.colorScheme.surfaceContainerLow,
            onDismissRequest = { memberToRemove = null },
            title = { Text("Удалить участника?") },
            text = { Text("Участник потеряет доступ к этой комнате. Его аккаунт и личные моменты останутся.") },
            confirmButton = {
                TextButton(onClick = {
                    memberToRemove = null
                    scope.launch {
                        runCatching { client.removeSpaceMember(accessToken, roomId, member.userId) }
                            .onSuccess { reload() }
                            .onFailure { error = it.message ?: "Не удалось удалить участника" }
                    }
                }) { Text("Удалить") }
            },
            dismissButton = { TextButton(onClick = { memberToRemove = null }) { Text("Отмена") } }
        )
    }
}

@Composable
private fun MemberRoleRow(
    member: RemoteSpaceMember,
    roles: List<RemoteSpaceRole>,
    canManage: Boolean,
    canRemove: Boolean,
    expanded: Boolean,
    onExpand: () -> Unit,
    onAssign: (RemoteSpaceRole) -> Unit,
    onRemove: () -> Unit
) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.weight(1f)) {
            Text(member.displayName, style = MaterialTheme.typography.bodyMedium)
            Text(member.roleName, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (canRemove) TextButton(onClick = onRemove) { Text("Удалить") }
        if (canManage) {
            Box {
                TextButton(onClick = onExpand) { Text("Назначить") }
                DropdownMenu(shape = MaterialTheme.shapes.medium, containerColor = MaterialTheme.colorScheme.surfaceContainerLow, tonalElevation = androidx.compose.ui.unit.Dp(0f), expanded = expanded, onDismissRequest = onExpand) {
                    OrbitMenuHeading("Назначить роль")
                    roles.forEach { role ->
                        DropdownMenuItem(text = { Text(role.name) }, onClick = { onAssign(role) })
                    }
                }
            }
        }
    }
}
