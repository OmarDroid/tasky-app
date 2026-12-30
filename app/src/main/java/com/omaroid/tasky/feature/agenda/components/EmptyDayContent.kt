package com.omaroid.tasky.feature.agenda.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.omaroid.tasky.R
import com.omaroid.tasky.feature.agenda.AgendaAction
import com.omaroid.tasky.feature.agenda.model.EmptyDay

@Composable
fun EmptyDayContent(
    emptyDay: EmptyDay,
    onAction: (AgendaAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .navigationBarsPadding()
            .padding(start = 16.dp, top = 8.dp, end = 16.dp, bottom = 88.dp), // clears the plus button
    ) {
        when (emptyDay) {
            EmptyDay.SYNCING -> SecondaryText(stringResource(R.string.loading))
            EmptyDay.SLOW_SYNC, EmptyDay.FREE, EmptyDay.FREE_NOT_SYNCED -> EmptyDayCard(
                title = stringResource(
                    if (emptyDay == EmptyDay.SLOW_SYNC) {
                        R.string.agenda_slow_sync_title
                    } else {
                        R.string.agenda_free_day_title
                    },
                ),
                message = stringResource(
                    when (emptyDay) {
                        EmptyDay.SLOW_SYNC -> R.string.agenda_slow_sync_message
                        EmptyDay.FREE_NOT_SYNCED -> R.string.agenda_free_day_not_synced
                        else -> R.string.agenda_free_day_message
                    },
                ),
                onAction = onAction,
            )
        }
    }
}

@Composable
private fun EmptyDayCard(
    title: String,
    message: String,
    onAction: (AgendaAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    var menuVisible by rememberSaveable { mutableStateOf(false) }

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.background,
            contentColor = MaterialTheme.colorScheme.onBackground,
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.onBackground.copy(alpha = 0.2f)),
    ) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
            Column(
                modifier = Modifier.semantics(mergeDescendants = true) {
                    liveRegion = LiveRegionMode.Polite
                },
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.headlineMedium,
                )
                Spacer(Modifier.height(4.dp))
                SecondaryText(message)
            }
            Spacer(Modifier.height(12.dp))
            Box {
                Button(
                    onClick = { menuVisible = true },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.onBackground,
                        contentColor = MaterialTheme.colorScheme.background,
                    ),
                    contentPadding = ButtonDefaults.ButtonWithIconContentPadding,
                ) {
                    Icon(Icons.Default.Add, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.agenda_free_day_add))
                }
                AgendaCreateMenu(
                    expanded = menuVisible,
                    onAction = { action ->
                        menuVisible = false
                        onAction(action)
                    },
                )
            }
        }
    }
}

@Composable
private fun SecondaryText(
    text: String,
    modifier: Modifier = Modifier,
) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f),
        modifier = modifier,
    )
}
