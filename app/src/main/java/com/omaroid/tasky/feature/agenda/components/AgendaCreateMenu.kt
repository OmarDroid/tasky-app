package com.omaroid.tasky.feature.agenda.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.omaroid.tasky.core.presentation.util.afterMenuExit
import com.omaroid.tasky.feature.agenda.AgendaAction

@Composable
fun AgendaCreateMenu(
    expanded: Boolean,
    onAction: (AgendaAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    var hasChosen by remember(expanded) { mutableStateOf(false) }

    // Mirror AgendaItemMenu.selectThenDismiss: close the type picker first, then defer the create
    // action so the dropdown's exit transition plays before navigation tears it out of composition.
    // The items stay tappable during that transition, only the first tap counts.
    fun dismissThen(action: AgendaAction) {
        if (!expanded || hasChosen) return
        hasChosen = true
        onAction(AgendaAction.OnTypePickerDismissed)
        scope.afterMenuExit { onAction(action) }
    }

    DropdownMenu(
        expanded = expanded,
        onDismissRequest = { onAction(AgendaAction.OnTypePickerDismissed) },
        modifier = modifier,
    ) {
        DropdownMenuItem(
            leadingIcon = { Icon(Icons.Default.CalendarMonth, null) },
            text = { Text("Event") },
            onClick = { dismissThen(AgendaAction.OnCreateEvent) },
        )
        DropdownMenuItem(
            leadingIcon = { Icon(Icons.Default.CheckCircle, null) },
            text = { Text("Task") },
            onClick = { dismissThen(AgendaAction.OnCreateTask) },
        )
        DropdownMenuItem(
            leadingIcon = { Icon(Icons.Default.Notifications, null) },
            text = { Text("Reminder") },
            onClick = { dismissThen(AgendaAction.OnCreateReminder) },
        )
    }
}
