package org.ascensionassociation.fltr.ui.activity

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DateRangePicker
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDateRangePickerState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/** How many days the Blocked tab lists by itself, today included. */
const val BLOCKED_DAYS = 7

/** The first day the Blocked tab lists by itself. */
fun firstBlockedDay(today: LocalDate): LocalDate = today.minusDays(BLOCKED_DAYS - 1L)

/** "Dec 1, 2026 – Dec 5, 2026", or one date when they're the same. */
fun formatRange(from: LocalDate, to: LocalDate): String {
    val f = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)
    return if (from == to) from.format(f) else "${from.format(f)} – ${to.format(f)}"
}

/** Picks the days to add to the Blocked tab, before those it lists by itself. The picker works in UTC days. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BlockRangeDialog(today: LocalDate, onPick: (LocalDate, LocalDate) -> Unit, onDismiss: () -> Unit) {
    val last = firstBlockedDay(today).minusDays(1)
    val state = rememberDateRangePickerState(
        initialDisplayedMonthMillis = last.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
        yearRange = 2026..last.year.coerceAtLeast(2026),
        selectableDates = object : SelectableDates {
            override fun isSelectableDate(utcTimeMillis: Long) = !day(utcTimeMillis).isAfter(last)
            override fun isSelectableYear(year: Int) = year <= last.year
        },
    )
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                shape = MaterialTheme.shapes.small,
                enabled = state.selectedStartDateMillis != null,
                onClick = {
                    val from = day(state.selectedStartDateMillis ?: return@TextButton)
                    // Only one day tapped: just that day.
                    onPick(from, state.selectedEndDateMillis?.let(::day) ?: from)
                },
            ) { Text("Load") }
        },
        dismissButton = { TextButton(shape = MaterialTheme.shapes.small, onClick = onDismiss) { Text("Cancel") } },
    ) {
        DateRangePicker(
            state = state,
            title = {
                Text(
                    "Tap the first and last day to load",
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = 20.dp),
                )
            },
            headline = {
                val from = state.selectedStartDateMillis?.let(::day)
                Text(
                    if (from == null) "No days picked" else formatRange(from, state.selectedEndDateMillis?.let(::day) ?: from),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(start = 24.dp, end = 12.dp, bottom = 12.dp),
                )
            },
            showModeToggle = false,
            modifier = Modifier.weight(1f),
        )
    }
}

private fun day(utcMillis: Long): LocalDate = Instant.ofEpochMilli(utcMillis).atZone(ZoneOffset.UTC).toLocalDate()
