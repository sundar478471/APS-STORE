package com.abiramipaperstores.inventory.users

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.abiramipaperstores.inventory.models.Permission
import com.abiramipaperstores.inventory.models.User
import com.abiramipaperstores.inventory.models.UserRole
import com.abiramipaperstores.inventory.ui.components.AppSearchBar
import com.abiramipaperstores.inventory.ui.components.ConfirmDialog
import com.abiramipaperstores.inventory.ui.components.EmptyStateView
import com.abiramipaperstores.inventory.ui.theme.GodownGreen
import com.abiramipaperstores.inventory.ui.theme.NavyPrimary
import com.abiramipaperstores.inventory.ui.theme.TextSecondaryLight
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StaffManagementScreen(
    viewModel: StaffViewModel,
) {
    val staffList by viewModel.staffList.collectAsState()
    val searchQuery by viewModel.searchQuery.collectAsState()
    val statusFilter by viewModel.statusFilter.collectAsState()
    val isSaving by viewModel.isSaving.collectAsState()
    val errorMessage by viewModel.errorMessage.collectAsState()
    val userCreated by viewModel.userCreated.collectAsState()

    var showAddUserDialog by remember { mutableStateOf(value = false) }
    var userToToggleStatus by remember { mutableStateOf<User?>(null) }
    var userToManagePermissions by remember { mutableStateOf<User?>(null) }
    var userToChangeRole by remember { mutableStateOf<User?>(null) }
    var userToViewDetails by remember { mutableStateOf<User?>(null) }
    var userToEditDetails by remember { mutableStateOf<User?>(null) }

    LaunchedEffect(userCreated) {
        if (userCreated) {
            showAddUserDialog = false
            viewModel.resetState()
        }
    }

    Scaffold(
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showAddUserDialog = true },
                containerColor = NavyPrimary,
                contentColor = MaterialTheme.colorScheme.onPrimary
            ) {
                Icon(Icons.Default.Add, contentDescription = "Add Staff Member")
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(16.dp)
        ) {
            Text(
                text = "Staff & Access Management",
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
            )

            Spacer(modifier = Modifier.height(12.dp))

            // Search Bar
            AppSearchBar(
                query = searchQuery,
                onQueryChange = { viewModel.onSearchQueryChange(it) },
                placeholder = "Search staff name, email, or mobile..."
            )

            Spacer(modifier = Modifier.height(10.dp))

            // Status Filter Chips
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                items(StaffStatusFilter.entries.toTypedArray()) { filter ->
                    FilterChip(
                        selected = statusFilter == filter,
                        onClick = { viewModel.onStatusFilterSelect(filter) },
                        label = { Text(filter.displayName) }
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            if (staffList.isEmpty()) {
                EmptyStateView(
                    message = "No staff members found matching your search.",
                    icon = Icons.Default.People
                )
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(staffList, key = { it.id }) { user ->
                        StaffMemberCard(
                            user = user,
                            onViewDetails = { userToViewDetails = user },
                            onEditDetails = { userToEditDetails = user },
                            onToggleStatus = { userToToggleStatus = user },
                            onManagePermissions = { userToManagePermissions = user },
                            onChangeRole = { userToChangeRole = user }
                        )
                    }
                }
            }
        }
    }

    // Add Staff Dialog Form
    if (showAddUserDialog) {
        AddStaffDialog(
            errorMessage = errorMessage,
            isSaving = isSaving,
            onDismiss = {
                showAddUserDialog = false
                viewModel.resetState()
            },
            onSave = { name, mobile, email, username, password, perms ->
                viewModel.createStaffUser(
                    username = username,
                    passwordHash = password,
                    fullName = name,
                    mobileNumber = mobile,
                    email = email,
                    assignedPermissions = perms
                )
            }
        )
    }

    // View Details Dialog
    if (userToViewDetails != null) {
        StaffDetailDialog(
            user = userToViewDetails!!,
            onDismiss = { userToViewDetails = null }
        )
    }

    // Edit Staff Details Dialog
    if (userToEditDetails != null) {
        val target = userToEditDetails!!
        EditStaffDialog(
            user = target,
            errorMessage = errorMessage,
            isSaving = isSaving,
            onDismiss = {
                userToEditDetails = null
                viewModel.resetState()
            },
            onSave = { name, mobile, email, username ->
                viewModel.updateStaffDetails(
                    userId = target.id,
                    fullName = name,
                    mobileNumber = mobile,
                    email = email,
                    username = username
                ) {
                    userToEditDetails = null
                    viewModel.resetState()
                }
            }
        )
    }

    // Confirmation Dialog for Staff Deactivation / Activation
    if (userToToggleStatus != null) {
        val target = userToToggleStatus!!
        val actionText = if (target.isActive) "Deactivate" else "Activate"
        ConfirmDialog(
            title = "$actionText Staff Account",
            message = if (target.isActive) {
                "Are you sure you want to deactivate ${target.fullName} (${target.username})?\n\n" +
                        "The staff member will immediately lose access to all store features."
            } else {
                "Activate staff account for ${target.fullName} (${target.username})?"
            },
            confirmText = actionText,
            onConfirm = {
                viewModel.toggleUserStatus(target.id, target.isActive)
                userToToggleStatus = null
            },
            onDismiss = { userToToggleStatus = null }
        )
    }

    // Confirmation Dialog for Role Change (STAFF <-> ADMIN)
    if (userToChangeRole != null) {
        val target = userToChangeRole!!
        val newRole = if (target.role == UserRole.ADMIN) UserRole.STAFF else UserRole.ADMIN
        ConfirmDialog(
            title = "Change User Role?",
            message = "Change ${target.email ?: target.fullName} from ${target.role.name} to ${newRole.name}?",
            confirmText = "Confirm",
            onConfirm = {
                viewModel.changeRole(target.id, newRole) {
                    userToChangeRole = null
                }
            },
            onDismiss = { userToChangeRole = null }
        )
    }

    // Permission Management Dialog
    if (userToManagePermissions != null) {
        val target = userToManagePermissions!!
        PermissionManagementDialog(
            user = target,
            isSaving = isSaving,
            onDismiss = { userToManagePermissions = null },
            onSavePermissions = { perms ->
                viewModel.updatePermissions(target.id, perms) {
                    userToManagePermissions = null
                }
            }
        )
    }
}

@Composable
fun StaffMemberCard(
    user: User,
    onViewDetails: () -> Unit,
    onEditDetails: () -> Unit,
    onToggleStatus: () -> Unit,
    onManagePermissions: () -> Unit,
    onChangeRole: () -> Unit
) {
    val sdf = SimpleDateFormat("dd MMM yyyy", Locale.getDefault())
    val createdStr = sdf.format(Date(user.createdAt))

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(12.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(user.fullName, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                    Surface(
                        color = NavyPrimary.copy(alpha = 0.1f),
                        shape = RoundedCornerShape(4.dp)
                    ) {
                        Text(
                            user.role.name,
                            style = MaterialTheme.typography.labelSmall.copy(color = NavyPrimary, fontWeight = FontWeight.Bold),
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }

                // Active / Inactive Switch
                Switch(
                    checked = user.isActive,
                    onCheckedChange = { onToggleStatus() }
                )
            }

            Text("Username: ${user.username} • Added: $createdStr", style = MaterialTheme.typography.bodySmall.copy(color = TextSecondaryLight))

            if (!user.mobileNumber.isNullOrBlank() || !user.email.isNullOrBlank()) {
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    if (!user.mobileNumber.isNullOrBlank()) {
                        Text("Mobile: ${user.mobileNumber}", style = MaterialTheme.typography.bodySmall)
                    }
                    if (!user.email.isNullOrBlank()) {
                        Text("Email: ${user.email}", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }

            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                OutlinedButton(
                    onClick = onViewDetails,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Default.Visibility, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("View", style = MaterialTheme.typography.labelMedium)
                }

                OutlinedButton(
                    onClick = onEditDetails,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(16.dp), tint = NavyPrimary)
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Edit", style = MaterialTheme.typography.labelMedium, color = NavyPrimary)
                }

                OutlinedButton(
                    onClick = onChangeRole,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                    modifier = Modifier.weight(1.2f)
                ) {
                    Icon(Icons.Default.SwapHoriz, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(if (user.role == UserRole.ADMIN) "→ Staff" else "→ Admin", style = MaterialTheme.typography.labelMedium)
                }

                if (user.role == UserRole.STAFF) {
                    OutlinedButton(
                        onClick = onManagePermissions,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                        modifier = Modifier.weight(1.2f)
                    ) {
                        Icon(Icons.Default.Security, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Perms", style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        }
    }
}

@Composable
fun StaffDetailDialog(
    user: User,
    onDismiss: () -> Unit
) {
    val sdf = SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault())
    val createdStr = sdf.format(Date(user.createdAt))
    val lastLoginStr = user.lastLogin?.let { sdf.format(Date(it)) } ?: "Never"

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Default.Person, contentDescription = null, tint = NavyPrimary)
                Text(user.fullName, fontWeight = FontWeight.Bold)
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                DetailRow("Role", user.role.name)
                DetailRow("Status", if (user.isActive) "Active" else "Inactive")
                DetailRow("Username", user.username)
                DetailRow("Email", user.email ?: "N/A")
                DetailRow("Mobile", user.mobileNumber ?: "N/A")
                DetailRow("Created Date", createdStr)
                DetailRow("Last Login", lastLoginStr)

                Spacer(modifier = Modifier.height(4.dp))
                Text("Assigned Permissions:", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelMedium)
                if (user.role == UserRole.ADMIN) {
                    Text("Administrator (All Permissions)", style = MaterialTheme.typography.bodySmall, color = NavyPrimary)
                } else if (user.assignedPermissions.isEmpty()) {
                    Text("No special permissions assigned", style = MaterialTheme.typography.bodySmall)
                } else {
                    user.assignedPermissions.forEach { perm ->
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(Icons.Default.Check, contentDescription = null, tint = GodownGreen, modifier = Modifier.size(16.dp))
                            Text(perm.displayName, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = onDismiss) {
                Text("Close")
            }
        }
    )
}

@Composable
fun DetailRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium.copy(color = TextSecondaryLight, fontWeight = FontWeight.Medium))
        Text(value, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold))
    }
}

@Composable
fun EditStaffDialog(
    user: User,
    errorMessage: String?,
    isSaving: Boolean,
    onDismiss: () -> Unit,
    onSave: (String, String, String, String) -> Unit
) {
    var name by remember { mutableStateOf(user.fullName) }
    var mobile by remember { mutableStateOf(user.mobileNumber.orEmpty()) }
    var email by remember { mutableStateOf(user.email.orEmpty()) }
    var username by remember { mutableStateOf(user.username) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Edit Staff Details — ${user.fullName}", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Full Name *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = mobile,
                    onValueChange = { mobile = it },
                    label = { Text("Mobile Number (10 Digits) *") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = email,
                    onValueChange = { email = it },
                    label = { Text("Email Address (@gmail.com)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = username,
                    onValueChange = { username = it },
                    label = { Text("Username *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                errorMessage?.let {
                    Text(
                        text = it,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(name, mobile, email, username) },
                enabled = (!isSaving) && name.isNotBlank() && (mobile.length >= 10) && username.isNotBlank()
            ) {
                if (isSaving) CircularProgressIndicator(color = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(20.dp))
                else Text("Update Changes")
            }
        },
        dismissButton = {
            OutlinedButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
fun AddStaffDialog(
    errorMessage: String?,
    isSaving: Boolean,
    onDismiss: () -> Unit,
    onSave: (String, String, String, String, String, List<Permission>) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var mobile by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var username by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var selectedPermissions by remember { mutableStateOf(User.defaultStaffPermissions) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add New Staff Account", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Full Name *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = mobile,
                    onValueChange = { mobile = it },
                    label = { Text("Mobile Number (10 Digits) *") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = email,
                    onValueChange = { email = it },
                    label = { Text("Email Address") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = username,
                    onValueChange = { username = it },
                    label = { Text("Username *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text("Password *") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Text("Assign Permissions:", fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 8.dp))
                User.assignableStaffPermissions.forEach { perm ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Checkbox(
                            checked = selectedPermissions.contains(perm),
                            onCheckedChange = { checked ->
                                selectedPermissions = if (checked) selectedPermissions + perm else selectedPermissions - perm
                            }
                        )
                        Text(perm.displayName, style = MaterialTheme.typography.bodyMedium)
                    }
                }

                errorMessage?.let {
                    Text(
                        text = it,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(name, mobile, email, username, password, selectedPermissions) },
                enabled = (!isSaving) && name.isNotBlank() && (mobile.length >= 10) && username.isNotBlank() && password.isNotBlank()
            ) {
                if (isSaving) CircularProgressIndicator(color = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(20.dp))
                else Text("Create Account")
            }
        },
        dismissButton = {
            OutlinedButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
fun PermissionManagementDialog(
    user: User,
    isSaving: Boolean,
    onDismiss: () -> Unit,
    onSavePermissions: (List<Permission>) -> Unit
) {
    var selectedPermissions by remember(user) { mutableStateOf(user.assignedPermissions) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Staff Permissions — ${user.fullName}", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "Configure operational permissions assigned to ${user.username}:",
                    style = MaterialTheme.typography.bodySmall.copy(color = MaterialTheme.colorScheme.outline)
                )

                Spacer(modifier = Modifier.height(8.dp))

                User.assignableStaffPermissions.forEach { perm ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 2.dp)
                    ) {
                        Checkbox(
                            checked = selectedPermissions.contains(perm),
                            onCheckedChange = { checked ->
                                selectedPermissions = if (checked) selectedPermissions + perm else selectedPermissions - perm
                            }
                        )
                        Text(perm.displayName, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSavePermissions(selectedPermissions) },
                enabled = !isSaving
            ) {
                if (isSaving) CircularProgressIndicator(color = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(20.dp))
                else Text("SAVE PERMISSIONS")
            }
        },
        dismissButton = {
            OutlinedButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
