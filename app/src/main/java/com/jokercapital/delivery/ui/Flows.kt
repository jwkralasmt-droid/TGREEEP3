package com.jokercapital.delivery.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import com.google.firebase.Timestamp
import kotlinx.coroutines.flow.Flow
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** null = still loading. */
@Composable
fun <T> Flow<T>.collectNullable(): State<T?> = collectAsState<T?, T?>(initial = null)

fun fmtTime(ts: Timestamp?): String =
    if (ts == null) "الآن" else SimpleDateFormat("dd/MM HH:mm", Locale.US).format(Date(ts.seconds * 1000))
