package com.flux.weather

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

internal data class CityPeak(val hour: Hour, val value: Double)

// Keep gaps in the timeline. A missing afternoon observation must not pull
// tomorrow's forecast into a six-hour comparison.
internal fun Weather.cityPeak(metric: Int): CityPeak? {
    val start = local.toLocalDateTime().withMinute(0).withSecond(0).withNano(0)
    val slots = hours.associateBy { it.time }
    return (0L..5L).map { offset ->
        val hour = slots[start.plusHours(offset)] ?: return null
        val value = when (metric) {
            0 -> hour.temp
            1 -> hour.rain.takeIf { it in 0..100 }?.toDouble() ?: return null
            else -> hour.wind.takeIf { it >= 0 } ?: return null
        }
        if (!value.isFinite()) return null
        CityPeak(hour, value)
    }.maxByOrNull { it.value }
}

private val readingTime = DateTimeFormatter.ofPattern("MMM d · HH:mm z", Locale.US)
private val peakTime = DateTimeFormatter.ofPattern("EEE HH:mm", Locale.US)

@Composable
internal fun CityComparison(m: Model) {
    var metric by rememberSaveable { mutableIntStateOf(0) }
    val loading = remember { mutableStateMapOf<String, Boolean>() }
    LaunchedEffect(m.cities, m.busy) {
        if (m.busy) return@LaunchedEffect
        val limit = Semaphore(3)
        m.cities.forEach { city ->
            loading[city.key] = true
            launch {
                try { limit.withPermit { m.loadPreview(city) } }
                finally { loading.remove(city.key) }
            }
        }
    }
    val colors = MaterialTheme.colorScheme
    val rows = m.cities.map { city ->
        val reading = m.preview(city)
        Triple(city, reading, reading?.cityPeak(metric))
    }.sortedByDescending { it.third?.value }
    LazyColumn(
        Modifier.fillMaxWidth().navigationBarsPadding(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 20.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Heavy("Compare cities", 23, Modifier.weight(1f), lines = 2)
                TextButton(onClick = { m.sheet = "" }) { Text("Close") }
            }
            Sub("Next 6 hours from each reading · local times")
            Seg(listOf("High", "Rain", "Wind"), metric, Modifier.fillMaxWidth().padding(vertical = 12.dp)) { metric = it }
            Sub(listOf("Highest temperature", "Peak precipitation chance", "Strongest wind")[metric],
                Modifier.padding(bottom = 8.dp))
        }
        itemsIndexed(rows, key = { _, row -> row.first.key }) { i, (city, reading, peak) ->
            val selected = city.key == m.place.key
            Surface(onClick = { m.choose(city) }, shape = ends(i, rows.size),
                color = if (selected) colors.primaryContainer else colors.surfaceContainerHigh) {
                Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Heavy(city.name, 19, lines = 2)
                        if (city.region.isNotBlank()) Text(city.region, style = MaterialTheme.typography.bodySmall)
                        Text(reading?.local?.format(readingTime) ?:
                            if (loading[city.key] == true || m.busy) "Loading…" else "Reading unavailable",
                            style = MaterialTheme.typography.bodySmall)
                        if (selected) Text("Selected", style = MaterialTheme.typography.labelMedium)
                    }
                    Spacer(Modifier.width(8.dp))
                    Column(horizontalAlignment = Alignment.End, modifier = Modifier.widthIn(max = 132.dp)) {
                        Heavy(when {
                            peak == null -> "—"
                            metric == 0 -> m.temp(peak.value)
                            metric == 1 -> "${peak.value.toInt()}%"
                            else -> m.wind(peak.value)
                        }, 22, lines = 2)
                        Text(peak?.hour?.time?.format(peakTime) ?: if (reading != null) "Incomplete" else "",
                            style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
        item {
            Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton({ m.sheet = "places" }, Modifier.weight(1f)) { Text("Add a city") }
                Button({ m.refreshAll() }, Modifier.weight(1f), enabled = !m.busy && loading.isEmpty()) {
                    Text(if (m.busy || loading.isNotEmpty()) "Updating…" else "Refresh all")
                }
            }
        }
    }
}
